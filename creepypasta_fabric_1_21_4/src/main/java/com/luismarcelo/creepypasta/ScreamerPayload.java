package com.luismarcelo.creepypasta;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

public record ScreamerPayload(int durationTicks) implements CustomPayload {
    public static final CustomPayload.Id<ScreamerPayload> ID = new CustomPayload.Id<>(CreepyPastaMod.id("screamer"));
    public static final PacketCodec<RegistryByteBuf, ScreamerPayload> CODEC = PacketCodec.tuple(
            PacketCodecs.VAR_INT,
            ScreamerPayload::durationTicks,
            ScreamerPayload::new
    );

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
