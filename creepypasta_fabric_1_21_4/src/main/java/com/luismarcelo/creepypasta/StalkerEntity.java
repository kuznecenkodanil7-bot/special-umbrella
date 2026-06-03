package com.luismarcelo.creepypasta;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import java.util.Comparator;
import java.util.List;

public class StalkerEntity extends ZombieEntity {
    private int seenCooldown = 0;
    private boolean awakened = false;

    public StalkerEntity(EntityType<? extends ZombieEntity> type, World world) {
        super(type, world);
        this.setCanPickUpLoot(false);
        this.setCustomNameVisible(false);
        this.experiencePoints = 0;
    }

    public static DefaultAttributeContainer.Builder createStalkerAttributes() {
        return ZombieEntity.createZombieAttributes()
                .add(EntityAttributes.GENERIC_MAX_HEALTH, 90.0D)
                .add(EntityAttributes.GENERIC_MOVEMENT_SPEED, 0.38D)
                .add(EntityAttributes.GENERIC_ATTACK_DAMAGE, 9.0D)
                .add(EntityAttributes.GENERIC_FOLLOW_RANGE, 96.0D)
                .add(EntityAttributes.GENERIC_KNOCKBACK_RESISTANCE, 1.0D);
    }

    @Override
    public void tick() {
        super.tick();
        this.setCustomNameVisible(false);
        this.setFireTicks(0);
        if (seenCooldown > 0) {
            seenCooldown--;
        }

        if (!(this.getWorld() instanceof ServerWorld world)) {
            return;
        }

        if (this.age % 70 == 0) {
            this.playSound(CreepyPastaMod.BREATH, 0.75F, 0.72F + this.random.nextFloat() * 0.14F);
        }

        ServerPlayerEntity target = closestPlayer(world, 84.0D);
        if (target == null) {
            awakened = false;
            this.getNavigation().stop();
            this.setVelocity(Vec3d.ZERO);
            return;
        }

        boolean playerSawIt = NightmareEvents.isPlayerLookingAt(target, this, 0.86D);
        if (!awakened && !playerSawIt) {
            this.getNavigation().stop();
            this.setVelocity(Vec3d.ZERO);
        }

        if (playerSawIt && seenCooldown <= 0) {
            awakened = true;
            seenCooldown = 20 * 14;
            this.setTarget(target);
            NightmareEvents.sendScreamer(target, 38);
            NightmareEvents.sendRandomHorrorMessage(target);
            if (this.random.nextBoolean()) {
                teleportCloseTo(target);
            } else {
                this.getNavigation().startMovingTo(target, 1.45D);
            }
        }

        if (awakened) {
            this.setTarget(target);
            this.getNavigation().startMovingTo(target, 1.35D);
        }

        if (this.squaredDistanceTo(target) < 2.2D) {
            NightmareEvents.entityTouchedPlayer(this, target);
        }

        if (this.age % 12 == 0) {
            breakNearbyBlocks(world);
        }
    }

    private ServerPlayerEntity closestPlayer(ServerWorld world, double radius) {
        List<ServerPlayerEntity> players = world.getPlayers(player -> !player.isSpectator() && !player.isCreative() && player.squaredDistanceTo(this) <= radius * radius);
        return players.stream().min(Comparator.comparingDouble(player -> player.squaredDistanceTo(this))).orElse(null);
    }

    private void teleportCloseTo(ServerPlayerEntity player) {
        if (!(this.getWorld() instanceof ServerWorld world)) {
            return;
        }
        for (int attempt = 0; attempt < 16; attempt++) {
            double angle = this.random.nextDouble() * Math.PI * 2.0D;
            double distance = 3.0D + this.random.nextDouble() * 6.0D;
            int x = (int) Math.floor(player.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(player.getZ() + Math.sin(angle) * distance);
            int y = world.getTopY(net.minecraft.world.Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z);
            BlockPos pos = new BlockPos(x, y, z);
            if (world.getBlockState(pos.down()).isSolidBlock(world, pos.down()) && world.isAir(pos) && world.isAir(pos.up())) {
                this.refreshPositionAndAngles(x + 0.5D, y, z + 0.5D, player.getYaw(), 0.0F);
                this.playSound(CreepyPastaMod.PRESENCE, 1.0F, 0.55F);
                return;
            }
        }
    }

    private void breakNearbyBlocks(ServerWorld world) {
        for (int i = 0; i < 3; i++) {
            BlockPos pos = this.getBlockPos().add(this.random.nextInt(7) - 3, this.random.nextInt(4), this.random.nextInt(7) - 3);
            BlockState state = world.getBlockState(pos);
            if (NightmareEvents.canCorrupt(state) && !state.isAir()) {
                world.setBlockState(pos, Blocks.AIR.getDefaultState(), 3);
                world.syncWorldEvent(2001, pos, net.minecraft.block.Block.getRawIdFromState(state));
            }
        }
    }

    @Override
    protected boolean burnsInDaylight() {
        return false;
    }

    @Override
    public boolean cannotDespawn() {
        return true;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return CreepyPastaMod.BREATH;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return CreepyPastaMod.PRESENCE;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return CreepyPastaMod.SCREAM;
    }

    @Override
    public boolean shouldRenderName() {
        return false;
    }

    @Override
    protected void mobTick(ServerWorld world) {
        super.mobTick(world);
        this.setFireTicks(0);
    }
}
