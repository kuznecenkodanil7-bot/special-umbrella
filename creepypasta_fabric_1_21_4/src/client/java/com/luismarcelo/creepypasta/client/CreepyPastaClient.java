package com.luismarcelo.creepypasta.client;

import com.luismarcelo.creepypasta.CreepyPastaMod;
import com.luismarcelo.creepypasta.ScreamerPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;

import java.util.concurrent.ThreadLocalRandom;

public final class CreepyPastaClient implements ClientModInitializer {
    private static final Identifier SCREAMER = CreepyPastaMod.id("textures/gui/screamer.png");
    private static int screamerTicks = 0;
    private static int shakeTicks = 0;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(CreepyPastaMod.STALKER, StalkerRenderer::new);

        ClientPlayNetworking.registerGlobalReceiver(ScreamerPayload.ID, (payload, context) -> context.client().execute(() -> triggerScreamer(payload.durationTicks())));

        HudRenderCallback.EVENT.register(CreepyPastaClient::renderScreamer);
    }

    private static void triggerScreamer(int ticks) {
        screamerTicks = Math.max(screamerTicks, ticks);
        shakeTicks = Math.max(shakeTicks, ticks + 10);
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null) {
            float pitch = 0.58F + ThreadLocalRandom.current().nextFloat() * 0.2F;
            client.player.playSoundToPlayer(CreepyPastaMod.SCREAM, SoundCategory.HOSTILE, 1.0F, pitch);
        }
    }

    private static void renderScreamer(DrawContext context, net.minecraft.client.render.RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) {
            return;
        }

        if (shakeTicks > 0) {
            shakeTicks--;
        }

        if (screamerTicks <= 0) {
            return;
        }

        screamerTicks--;
        int width = context.getScaledWindowWidth();
        int height = context.getScaledWindowHeight();
        int jitterX = 0;
        int jitterY = 0;
        if (shakeTicks > 0) {
            jitterX = ThreadLocalRandom.current().nextInt(-8, 9);
            jitterY = ThreadLocalRandom.current().nextInt(-5, 6);
        }

        context.fill(0, 0, width, height, 0xFF000000);
        context.drawTexture(RenderLayer::getGuiTextured, SCREAMER, jitterX, jitterY, 0.0F, 0.0F, width + 16, height + 10, 1280, 720);
        if (screamerTicks % 3 == 0) {
            context.fill(0, 0, width, height, 0x55FF0000);
        }
    }
}
