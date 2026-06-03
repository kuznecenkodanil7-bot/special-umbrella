package com.luismarcelo.creepypasta;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.mob.ZombieEntity;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class CreepyPastaMod implements ModInitializer {
    public static final String MOD_ID = "creepypasta";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final RegistryKey<World> NIGHTMARE_WORLD = RegistryKey.of(RegistryKeys.WORLD, id("nightmare"));

    public static final SoundEvent SCREAM = registerSound("scream");
    public static final SoundEvent BREATH = registerSound("breath");
    public static final SoundEvent PRESENCE = registerSound("presence");

    public static final EntityType<ZombieEntity> STALKER = registerStalker();

    @Override
    public void onInitialize() {
        CreepyConfig.load();
        PayloadTypeRegistry.playS2C().register(ScreamerPayload.ID, ScreamerPayload.CODEC);
        FabricDefaultAttributeRegistry.register(STALKER, StalkerEntity.createStalkerAttributes());
        ServerTickEvents.END_SERVER_TICK.register(NightmareEvents::serverTick);
        LOGGER.info("Full Creepypasta initialized.");
    }

    public static Identifier id(String path) {
        return Identifier.of(MOD_ID, path);
    }

    private static SoundEvent registerSound(String name) {
        Identifier identifier = id(name);
        return Registry.register(Registries.SOUND_EVENT, identifier, SoundEvent.of(identifier));
    }

    @SuppressWarnings("unchecked")
    private static EntityType<ZombieEntity> registerStalker() {
        RegistryKey<EntityType<?>> key = RegistryKey.of(RegistryKeys.ENTITY_TYPE, id("stalker"));
        EntityType<ZombieEntity> type = EntityType.Builder.<ZombieEntity>create(StalkerEntity::new, SpawnGroup.MONSTER)
                .dimensions(0.6F, 1.95F)
                .eyeHeight(1.62F)
                .maxTrackingRange(96)
                .trackingTickInterval(1)
                .build(key);
        return (EntityType<ZombieEntity>) Registry.register(Registries.ENTITY_TYPE, key, type);
    }
}
