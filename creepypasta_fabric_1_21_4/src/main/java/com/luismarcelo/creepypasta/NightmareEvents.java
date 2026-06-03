package com.luismarcelo.creepypasta;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.NetherPortalBlock;
import net.minecraft.block.SignBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.block.entity.SignBlockEntity;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;
import net.minecraft.world.World;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class NightmareEvents {
    private static final Map<UUID, Integer> PHASE = new HashMap<>();
    private static final Map<UUID, Integer> SCREAMER_COOLDOWN = new HashMap<>();
    private static final Map<UUID, Integer> TOUCH_COOLDOWN = new HashMap<>();
    private static final BlockPos EXIT_PORTAL = new BlockPos(0, 64, 90);

    private static final String[] HORROR_MESSAGES = {
            "§4ты уже был здесь",
            "§8[chat desync] §4HELP!!!",
            "§4не смотри назад",
            "§8сообщение не доставлено",
            "§4выход смотрит на тебя",
            "§k|||§r §4она не одна §k|||",
            "§4ты слышишь дыхание?",
            "§8ошибка чанка: память заражена",
            "§4портал ждёт",
            "§8HELP!!! HELP!!! HELP!!!"
    };

    private NightmareEvents() {}

    public static void serverTick(MinecraftServer server) {
        if (server.getTicks() % 20 != 0) {
            return;
        }

        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            tickPlayer(server, player);
        }
    }

    private static void tickPlayer(MinecraftServer server, ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        int phase = PHASE.getOrDefault(uuid, 0);
        boolean nightmare = player.getServerWorld().getRegistryKey().equals(CreepyPastaMod.NIGHTMARE_WORLD);
        int increase = nightmare ? 5 : 1;
        phase = Math.min(CreepyConfig.MAX_PHASE, phase + increase);
        PHASE.put(uuid, phase);

        int screamerTimer = SCREAMER_COOLDOWN.compute(uuid, (id, value) -> value == null || value <= 0 ? nextScreamerDelay() : value - 20);
        if (screamerTimer <= 0) {
            sendScreamer(player, nightmare ? 32 : 24);
            SCREAMER_COOLDOWN.put(uuid, nextScreamerDelay());
        }

        ServerWorld world = player.getServerWorld();
        randomAtmosphere(world, player, phase, nightmare);

        if (CreepyConfig.ENABLE_WORLD_DAMAGE && phase > 260) {
            corruptAroundPlayer(world, player, phase, nightmare);
        }

        if (phase > 360 && !nightmare) {
            ensureStalkerNearPlayer(world, player, false);
        }

        if (nightmare) {
            decorateNightmare(world, player.getBlockPos());
            ensureExitPortal(world);
            ensureSingleGuardian(world);
            if (isInsideExitPortal(world, player.getBlockPos())) {
                teleportBack(server, player);
            }
        }
    }

    private static int nextScreamerDelay() {
        int extra = Math.max(20, CreepyConfig.RANDOM_SCREAMER_EXTRA_TICKS);
        return CreepyConfig.RANDOM_SCREAMER_MIN_TICKS + ThreadLocalRandom.current().nextInt(extra);
    }

    private static void randomAtmosphere(ServerWorld world, ServerPlayerEntity player, int phase, boolean nightmare) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        if (CreepyConfig.ENABLE_CHAT_GLITCHES && phase > 90 && random.nextInt(nightmare ? 85 : 180) == 0) {
            sendRandomHorrorMessage(player);
        }

        if (phase > 120 && random.nextInt(nightmare ? 55 : 130) == 0) {
            player.playSoundToPlayer(CreepyPastaMod.PRESENCE, SoundCategory.AMBIENT, nightmare ? 1.1F : 0.75F, 0.55F + random.nextFloat() * 0.25F);
        }

        if (CreepyConfig.ENABLE_LIGHTNING && phase > 190 && random.nextInt(nightmare ? 70 : 240) == 0) {
            strikeFakeLightning(world, player.getBlockPos().add(random.nextInt(-18, 19), 0, random.nextInt(-18, 19)));
        }

        if (CreepyConfig.ENABLE_DAY_NIGHT_GLITCH && phase > 230 && !nightmare && random.nextInt(600) == 0) {
            long time = world.getTimeOfDay() % 24000L;
            world.setTimeOfDay(time < 12000L ? 18000L : 6000L);
        }

        if (phase > 210 && random.nextInt(nightmare ? 65 : 170) == 0) {
            placeHelpSign(world, surfaceNear(world, player.getBlockPos(), 12));
        }
    }

    public static void sendRandomHorrorMessage(ServerPlayerEntity player) {
        String text = HORROR_MESSAGES[ThreadLocalRandom.current().nextInt(HORROR_MESSAGES.length)];
        player.sendMessage(Text.literal(text), false);
    }

    public static void sendScreamer(ServerPlayerEntity player, int ticks) {
        ServerPlayNetworking.send(player, new ScreamerPayload(Math.max(8, ticks)));
        player.playSoundToPlayer(CreepyPastaMod.SCREAM, SoundCategory.HOSTILE, 1.0F, 0.62F + ThreadLocalRandom.current().nextFloat() * 0.2F);
    }

    public static void entityTouchedPlayer(StalkerEntity stalker, ServerPlayerEntity player) {
        UUID uuid = player.getUuid();
        int cooldown = TOUCH_COOLDOWN.getOrDefault(uuid, 0);
        if (cooldown > 0) {
            TOUCH_COOLDOWN.put(uuid, cooldown - 1);
            return;
        }
        TOUCH_COOLDOWN.put(uuid, 10);
        sendScreamer(player, 54);
        sendRandomHorrorMessage(player);
        teleportToNightmare(stalker, player);
    }

    private static void teleportToNightmare(StalkerEntity stalker, ServerPlayerEntity player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ServerWorld nightmare = server.getWorld(CreepyPastaMod.NIGHTMARE_WORLD);
        if (nightmare == null) {
            player.sendMessage(Text.literal("§4nightmare dimension missing"), false);
            return;
        }
        BlockPos arrival = new BlockPos(ThreadLocalRandom.current().nextInt(-60, 61), 65, ThreadLocalRandom.current().nextInt(-60, 61));
        clearSpawnSpace(nightmare, arrival);
        decorateNightmare(nightmare, arrival);
        ensureExitPortal(nightmare);
        ensureSingleGuardian(nightmare);
        PHASE.put(player.getUuid(), Math.max(PHASE.getOrDefault(player.getUuid(), 0), 620));
        player.teleport(nightmare, arrival.getX() + 0.5D, arrival.getY() + 1.0D, arrival.getZ() + 0.5D, Set.<PositionFlag>of(), player.getYaw(), player.getPitch(), true);
        stalker.discard();
    }

    private static void teleportBack(MinecraftServer server, ServerPlayerEntity player) {
        ServerWorld overworld = server.getWorld(World.OVERWORLD);
        if (overworld == null) {
            return;
        }
        BlockPos spawn = overworld.getSpawnPos();
        clearSpawnSpace(overworld, spawn);
        player.teleport(overworld, spawn.getX() + 0.5D, spawn.getY() + 1.0D, spawn.getZ() + 0.5D, Set.<PositionFlag>of(), player.getYaw(), player.getPitch(), true);
        player.sendMessage(Text.literal("§8ты выбрался. пока."), false);
        sendScreamer(player, 20);
    }

    private static void ensureStalkerNearPlayer(ServerWorld world, ServerPlayerEntity player, boolean force) {
        if (!force && ThreadLocalRandom.current().nextInt(160) != 0) {
            return;
        }
        Box box = player.getBoundingBox().expand(96.0D);
        List<ZombieEntity> existing = world.getEntitiesByType(CreepyPastaMod.STALKER, box, Entity::isAlive);
        if (!existing.isEmpty()) {
            return;
        }
        BlockPos pos = surfaceNear(world, player.getBlockPos(), 38);
        if (pos == null) {
            return;
        }
        StalkerEntity entity = new StalkerEntity(CreepyPastaMod.STALKER, world);
        entity.refreshPositionAndAngles(pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D, ThreadLocalRandom.current().nextFloat() * 360.0F, 0.0F);
        world.spawnEntity(entity);
    }

    private static void ensureSingleGuardian(ServerWorld world) {
        Box guardBox = new Box(EXIT_PORTAL).expand(140.0D);
        List<ZombieEntity> stalkers = world.getEntitiesByType(CreepyPastaMod.STALKER, guardBox, Entity::isAlive);
        for (int i = 1; i < stalkers.size(); i++) {
            stalkers.get(i).discard();
        }
        if (!stalkers.isEmpty()) {
            ZombieEntity first = stalkers.get(0);
            if (first.squaredDistanceTo(Vec3d.ofCenter(EXIT_PORTAL)) > 2600.0D) {
                first.refreshPositionAndAngles(EXIT_PORTAL.getX() + 0.5D, EXIT_PORTAL.getY() + 1.0D, EXIT_PORTAL.getZ() - 8.5D, 180.0F, 0.0F);
            }
            return;
        }
        StalkerEntity guardian = new StalkerEntity(CreepyPastaMod.STALKER, world);
        guardian.refreshPositionAndAngles(EXIT_PORTAL.getX() + 0.5D, EXIT_PORTAL.getY() + 1.0D, EXIT_PORTAL.getZ() - 8.5D, 180.0F, 0.0F);
        world.spawnEntity(guardian);
    }

    private static void ensureExitPortal(ServerWorld world) {
        clearSpawnSpace(world, EXIT_PORTAL);
        for (int y = 0; y <= 4; y++) {
            world.setBlockState(EXIT_PORTAL.add(-2, y, 0), Blocks.CRYING_OBSIDIAN.getDefaultState(), 3);
            world.setBlockState(EXIT_PORTAL.add(2, y, 0), Blocks.CRYING_OBSIDIAN.getDefaultState(), 3);
        }
        for (int x = -2; x <= 2; x++) {
            world.setBlockState(EXIT_PORTAL.add(x, 0, 0), Blocks.CRYING_OBSIDIAN.getDefaultState(), 3);
            world.setBlockState(EXIT_PORTAL.add(x, 4, 0), Blocks.CRYING_OBSIDIAN.getDefaultState(), 3);
        }
        BlockState portal = Blocks.NETHER_PORTAL.getDefaultState().with(NetherPortalBlock.AXIS, Direction.Axis.X);
        for (int x = -1; x <= 1; x++) {
            for (int y = 1; y <= 3; y++) {
                world.setBlockState(EXIT_PORTAL.add(x, y, 0), portal, 3);
            }
        }
        placeCross(world, EXIT_PORTAL.add(-6, 0, -3));
        placeCross(world, EXIT_PORTAL.add(6, 0, -3));
        placeHelpSign(world, EXIT_PORTAL.add(0, 0, -5));
    }

    private static boolean isInsideExitPortal(ServerWorld world, BlockPos pos) {
        for (BlockPos check : BlockPos.iterate(pos.add(-1, -1, -1), pos.add(1, 2, 1))) {
            if (world.getBlockState(check).isOf(Blocks.NETHER_PORTAL) && check.getManhattanDistance(EXIT_PORTAL) < 8) {
                return true;
            }
        }
        return false;
    }

    private static void decorateNightmare(ServerWorld world, BlockPos center) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 8; i++) {
            BlockPos pos = surfaceNear(world, center, 42);
            if (pos == null) continue;
            int roll = random.nextInt(100);
            if (roll < 35) placeDeadTree(world, pos);
            else if (roll < 65) placeCross(world, pos);
            else if (roll < 85) placeHelpSign(world, pos);
            else corruptColumn(world, pos, 3 + random.nextInt(9));
        }
    }

    private static void corruptAroundPlayer(ServerWorld world, ServerPlayerEntity player, int phase, boolean nightmare) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int attempts = nightmare ? 18 : Math.max(2, phase / 120);
        for (int i = 0; i < attempts; i++) {
            BlockPos pos = player.getBlockPos().add(random.nextInt(-18, 19), random.nextInt(-4, 5), random.nextInt(-18, 19));
            BlockState state = world.getBlockState(pos);
            if (!canCorrupt(state)) {
                continue;
            }
            corruptBlock(world, pos, state, phase, nightmare);
        }

        if (phase > 520 && random.nextInt(nightmare ? 7 : 45) == 0) {
            ruptureChunk(world, new ChunkPos(player.getBlockPos()), nightmare);
        }
    }

    private static void corruptBlock(ServerWorld world, BlockPos pos, BlockState state, int phase, boolean nightmare) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int roll = random.nextInt(1000);
        if (roll < (nightmare ? 140 : phase / 12)) {
            world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
            world.syncWorldEvent(2001, pos, net.minecraft.block.Block.getRawIdFromState(state));
            return;
        }
        if (state.isOf(Blocks.GRASS_BLOCK) || state.isOf(Blocks.DIRT) || state.isOf(Blocks.PODZOL)) {
            world.setBlockState(pos, (random.nextBoolean() ? Blocks.SOUL_SOIL : Blocks.COARSE_DIRT).getDefaultState(), 3);
        } else if (state.isOf(Blocks.STONE) || state.isOf(Blocks.COBBLESTONE) || state.isOf(Blocks.DEEPSLATE)) {
            world.setBlockState(pos, (random.nextBoolean() ? Blocks.BLACKSTONE : Blocks.CRYING_OBSIDIAN).getDefaultState(), 3);
        } else if (state.isIn(net.minecraft.registry.tag.BlockTags.LOGS)) {
            world.setBlockState(pos, Blocks.STRIPPED_DARK_OAK_LOG.getDefaultState(), 3);
        } else if (state.isIn(net.minecraft.registry.tag.BlockTags.LEAVES)) {
            world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
        }
    }

    private static void ruptureChunk(ServerWorld world, ChunkPos chunk, boolean nightmare) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int baseX = chunk.getStartX();
        int baseZ = chunk.getStartZ();
        int cuts = nightmare ? 6 : 3;
        for (int c = 0; c < cuts; c++) {
            int x = baseX + random.nextInt(16);
            int z = baseZ + random.nextInt(16);
            int top = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            for (int y = Math.max(world.getBottomY(), top - 18); y <= top + 4; y++) {
                BlockPos pos = new BlockPos(x, y, z);
                BlockState state = world.getBlockState(pos);
                if (canCorrupt(state)) {
                    world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
                }
            }
        }
    }

    private static void strikeFakeLightning(ServerWorld world, BlockPos near) {
        LightningEntity lightning = EntityType.LIGHTNING_BOLT.create(world);
        if (lightning == null) {
            return;
        }
        int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, near.getX(), near.getZ());
        lightning.refreshPositionAfterTeleport(near.getX() + 0.5D, y, near.getZ() + 0.5D);
        lightning.setCosmetic(true);
        world.spawnEntity(lightning);
    }

    public static boolean isPlayerLookingAt(ServerPlayerEntity player, Entity entity, double threshold) {
        Vec3d look = player.getRotationVec(1.0F).normalize();
        Vec3d direction = entity.getEyePos().subtract(player.getEyePos()).normalize();
        double dot = look.dotProduct(direction);
        return dot > threshold && player.squaredDistanceTo(entity) < 84.0D * 84.0D;
    }

    public static boolean canCorrupt(BlockState state) {
        return !state.isAir()
                && !state.isOf(Blocks.BEDROCK)
                && !state.isOf(Blocks.END_PORTAL)
                && !state.isOf(Blocks.END_PORTAL_FRAME)
                && !state.isOf(Blocks.NETHER_PORTAL)
                && !state.isOf(Blocks.COMMAND_BLOCK)
                && !state.isOf(Blocks.CHAIN_COMMAND_BLOCK)
                && !state.isOf(Blocks.REPEATING_COMMAND_BLOCK)
                && !state.hasBlockEntity();
    }

    private static BlockPos surfaceNear(ServerWorld world, BlockPos center, int radius) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 20; attempt++) {
            int x = center.getX() + random.nextInt(-radius, radius + 1);
            int z = center.getZ() + random.nextInt(-radius, radius + 1);
            int y = world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            if (world.getBlockState(pos.down()).isSolidBlock(world, pos.down()) && world.isAir(pos)) {
                return pos;
            }
        }
        return null;
    }

    private static void clearSpawnSpace(ServerWorld world, BlockPos pos) {
        BlockPos ground = pos.down();
        if (world.getBlockState(ground).isAir()) {
            world.setBlockState(ground, Blocks.BLACKSTONE.getDefaultState(), 3);
        }
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                for (int y = 0; y <= 4; y++) {
                    BlockPos clear = pos.add(x, y, z);
                    if (canCorrupt(world.getBlockState(clear))) {
                        world.setBlockState(clear, Blocks.AIR.getDefaultState(), 3);
                    }
                }
            }
        }
    }

    private static void placeDeadTree(ServerWorld world, BlockPos pos) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int height = 5 + random.nextInt(5);
        for (int y = 0; y < height; y++) {
            world.setBlockState(pos.up(y), Blocks.STRIPPED_DARK_OAK_LOG.getDefaultState(), 3);
        }
        for (Direction direction : Direction.Type.HORIZONTAL) {
            if (random.nextBoolean()) {
                int branchY = 2 + random.nextInt(Math.max(1, height - 2));
                world.setBlockState(pos.up(branchY).offset(direction), Blocks.STRIPPED_DARK_OAK_LOG.getDefaultState(), 3);
                if (random.nextBoolean()) {
                    world.setBlockState(pos.up(branchY).offset(direction, 2), Blocks.STRIPPED_DARK_OAK_LOG.getDefaultState(), 3);
                }
            }
        }
    }

    private static void placeCross(ServerWorld world, BlockPos pos) {
        for (int y = 0; y < 5; y++) {
            world.setBlockState(pos.up(y), Blocks.DEEPSLATE_BRICKS.getDefaultState(), 3);
        }
        world.setBlockState(pos.up(3).west(), Blocks.DEEPSLATE_BRICKS.getDefaultState(), 3);
        world.setBlockState(pos.up(3).east(), Blocks.DEEPSLATE_BRICKS.getDefaultState(), 3);
        world.setBlockState(pos.up(5), Blocks.CHAIN.getDefaultState(), 3);
    }

    private static void placeHelpSign(ServerWorld world, BlockPos pos) {
        if (pos == null) {
            return;
        }
        BlockPos signPos = pos;
        if (!world.isAir(signPos)) {
            signPos = pos.up();
        }
        BlockState state = Blocks.OAK_SIGN.getDefaultState().with(SignBlock.ROTATION, ThreadLocalRandom.current().nextInt(16));
        world.setBlockState(signPos, state, 3);
        BlockEntity blockEntity = world.getBlockEntity(signPos);
        if (blockEntity instanceof SignBlockEntity sign) {
            sign.changeText(text -> text
                    .withMessage(0, Text.literal("HELP!!!").formatted(Formatting.DARK_RED))
                    .withMessage(1, Text.literal("NO EXIT").formatted(Formatting.BLACK))
                    .withMessage(2, Text.literal("HELP!!!").formatted(Formatting.DARK_RED))
                    .withMessage(3, Text.literal("RUN").formatted(Formatting.DARK_GRAY)), true);
            sign.markDirty();
        }
    }

    private static void corruptColumn(ServerWorld world, BlockPos pos, int height) {
        for (int y = 0; y < height; y++) {
            world.setBlockState(pos.up(y), (y % 2 == 0 ? Blocks.BLACKSTONE : Blocks.CRYING_OBSIDIAN).getDefaultState(), 3);
        }
    }
}
