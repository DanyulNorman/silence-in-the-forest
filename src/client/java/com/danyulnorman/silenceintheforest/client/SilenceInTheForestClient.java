package com.danyulnorman.silenceintheforest.client;

import com.danyulnorman.silenceintheforest.PresenceTracker;
import com.danyulnorman.silenceintheforest.SifConfig;
import com.danyulnorman.silenceintheforest.SifEntities;
import com.danyulnorman.silenceintheforest.SifPackets;
import com.danyulnorman.silenceintheforest.client.render.VashtaShadowRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class SilenceInTheForestClient implements ClientModInitializer {

    private static final float SHADOW_Y_OFFSET = 0.01f;

    private static final float SECOND_SHADOW_RADIUS = 0.5f;
    private static final float SECOND_SHADOW_ALPHA = 0.5f;
    // How far behind the player (in their facing direction) the second shadow targets
    private static final double SECOND_SHADOW_BEHIND = 0.4;
    // Lerp factor per frame — lower = more lag, creepier catch-up on turns
    private static final float SECOND_SHADOW_LAG = 0.05f;

    // Use vanilla's own shadow texture so the second shadow is indistinguishable from the first
    private static final ResourceLocation SHADOW_TEXTURE =
            new ResourceLocation("minecraft", "textures/misc/shadow.png");
    private static final ResourceLocation VIGNETTE_TEXTURE =
            new ResourceLocation("minecraft", "textures/misc/vignette.png");

    // Countdown duration — authoritative value lives in PresenceTracker.COUNTDOWN_SECONDS
    private static final float VIGNETTE_INTENSITY_END   = 0.97f;
    // Second-pass intensity added in the second half of the countdown for tunneling effect
    private static final float VIGNETTE_TUNNEL_MAX = 0.7f;

    // Synced from server via MARK_SYNC packet
    private final Set<UUID> markedPlayers = new HashSet<>();
    // Per-player lagged world position for the second shadow
    private final Map<UUID, Vec3> laggedPositions = new HashMap<>();
    // Server-authoritative remaining countdown seconds per player (updated every MARK_SYNC)
    private final Map<UUID, Float> remainingSeconds = new HashMap<>();
    // Wall-clock ms when each remainingSeconds entry was last received
    private final Map<UUID, Long> lastSyncMs = new HashMap<>();

    // Synced from server via TREE_DEBUG_SYNC packet (only populated when SifConfig.DEBUG_TREES is on)
    private final List<BlockPos> debugActiveTrees = new ArrayList<>();
    private final List<BlockPos> debugInfectedBlocks = new ArrayList<>();

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(SifEntities.VASHTA_SHADOW, VashtaShadowRenderer::new);
        registerPacketReceiver();
        registerTreeDebugReceiver();
        registerWorldRenderer();
        registerHudRenderer();
    }

    private void registerPacketReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(SifPackets.MARK_SYNC, (client, handler, buf, responseSender) -> {
            int count = buf.readInt();
            Map<UUID, Float> receivedRemaining = new HashMap<>();
            for (int i = 0; i < count; i++) {
                UUID uuid = buf.readUUID();
                float remaining = buf.readFloat();
                receivedRemaining.put(uuid, remaining);
            }
            client.execute(() -> {
                long now = System.currentTimeMillis();
                Set<UUID> received = receivedRemaining.keySet();
                // Clean up state for players no longer marked
                markedPlayers.stream()
                        .filter(uuid -> !received.contains(uuid))
                        .forEach(uuid -> { laggedPositions.remove(uuid); remainingSeconds.remove(uuid); lastSyncMs.remove(uuid); });
                markedPlayers.clear();
                markedPlayers.addAll(received);
                // Store server-authoritative remaining time with the timestamp of this sync
                receivedRemaining.forEach((uuid, rem) -> {
                    remainingSeconds.put(uuid, rem);
                    lastSyncMs.put(uuid, now);
                });
            });
        });
    }

    private void registerWorldRenderer() {
        WorldRenderEvents.AFTER_ENTITIES.register(context -> {
            Minecraft client = Minecraft.getInstance();
            if (client.level == null) return;

            PoseStack matrices = context.matrixStack();
            if (matrices == null) return;

            Vec3 cameraPos = context.camera().getPosition();
            float partialTick = context.tickDelta();

            for (Player player : client.level.players()) {
                UUID uuid = player.getUUID();
                if (!markedPlayers.contains(uuid)) continue;

                // Target: SECOND_SHADOW_BEHIND blocks behind the player's facing direction,
                // pinned to the block surface below (shadow stays on ground when player jumps)
                Vec3 playerPos = player.getPosition(partialTick);
                float yaw = Mth.lerp(partialTick, player.yRotO, player.getYRot());
                float yawRad = (float) Math.toRadians(yaw);
                double targetX = playerPos.x + Math.sin(yawRad) * SECOND_SHADOW_BEHIND;
                double targetZ = playerPos.z - Math.cos(yawRad) * SECOND_SHADOW_BEHIND;
                double surfaceY = client.level.getHeight(
                        Heightmap.Types.MOTION_BLOCKING, Mth.floor(targetX), Mth.floor(targetZ));
                Vec3 target = new Vec3(targetX, surfaceY, targetZ);

                // Lerp the stored position toward the target each frame — creates the lag/catch-up feel
                Vec3 current = laggedPositions.getOrDefault(uuid, target);
                Vec3 lagged = new Vec3(
                        current.x + (target.x - current.x) * SECOND_SHADOW_LAG,
                        target.y,
                        current.z + (target.z - current.z) * SECOND_SHADOW_LAG
                );
                laggedPositions.put(uuid, lagged);

                renderBlobShadow(matrices, lagged, cameraPos, SECOND_SHADOW_RADIUS, SECOND_SHADOW_ALPHA);
            }

            // Debug outlines: use context.consumers() so Fabric manages the buffer lifecycle —
            // creating an isolated BufferBuilder and calling endBatch() here corrupts the
            // Tesselator state that renderBlobShadow runs in immediately after.
            if (SifConfig.DEBUG_TREES && (!debugActiveTrees.isEmpty() || !debugInfectedBlocks.isEmpty())) {
                MultiBufferSource consumers = context.consumers();
                if (consumers != null) {
                    var lines = consumers.getBuffer(RenderType.lines());
                    for (BlockPos pos : debugActiveTrees) {
                        double dx = pos.getX() - cameraPos.x;
                        double dy = pos.getY() - cameraPos.y;
                        double dz = pos.getZ() - cameraPos.z;
                        LevelRenderer.renderLineBox(matrices, lines,
                                dx - 0.05, dy - 0.05, dz - 0.05,
                                dx + 1.05, dy + 7.0,  dz + 1.05,
                                1f, 0f, 0f, 1f);
                    }
                    for (BlockPos pos : debugInfectedBlocks) {
                        double dx = pos.getX() - cameraPos.x;
                        double dy = pos.getY() - cameraPos.y;
                        double dz = pos.getZ() - cameraPos.z;
                        LevelRenderer.renderLineBox(matrices, lines,
                                dx - 0.02, dy - 0.02, dz - 0.02,
                                dx + 1.02, dy + 1.02, dz + 1.02,
                                1f, 0f, 1f, 1f);
                    }
                }
            }
        });
    }

    private void registerHudRenderer() {
        HudRenderCallback.EVENT.register((drawContext, tickDelta) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || !markedPlayers.contains(client.player.getUUID())) return;

            int w = client.getWindow().getGuiScaledWidth();
            int h = client.getWindow().getGuiScaledHeight();

            // Compute countdown progress from server-authoritative remaining time.
            // Interpolate between 1-second syncs using elapsed wall-clock time.
            // This stays accurate even when the server countdown runs at a variable rate
            // (idle = 2x faster, sprint = 0.25x slower than real time).
            UUID localUUID = client.player.getUUID();
            Float lastRemaining = remainingSeconds.get(localUUID);
            Long lastSync = lastSyncMs.get(localUUID);
            float progress;
            if (lastRemaining != null && lastSync != null) {
                float elapsedSinceSync = (System.currentTimeMillis() - lastSync) / 1000f;
                float currentRemaining = Math.max(0f, lastRemaining - elapsedSinceSync);
                progress = Math.min(1f - currentRemaining / PresenceTracker.COUNTDOWN_SECONDS, 1f);
            } else {
                progress = 0f;
            }

            // sqrt curve: darkens noticeably within the first 30 seconds even at night,
            // rather than the imperceptible linear ramp-up that could expire before being seen.
            float intensity = (float) Math.sqrt(progress) * VIGNETTE_INTENSITY_END;
            // Second pass intensity: ramps in during the second half of the countdown.
            // Two passes compound as dst*(1-I)^2, steepening the gradient and narrowing the clear center.
            float tunnelIntensity = progress > 0.5f
                    ? Mth.lerp((progress - 0.5f) * 2f, 0f, VIGNETTE_TUNNEL_MAX)
                    : 0f;

            // Darken blend: white texture pixels darken the scene, black pixels = no effect.
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(
                    GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                    GlStateManager.SourceFactor.ONE,  GlStateManager.DestFactor.ZERO);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, VIGNETTE_TEXTURE);
            var matrix = drawContext.pose().last().pose();
            Tesselator tesselator = Tesselator.getInstance();
            BufferBuilder buf = tesselator.getBuilder();

            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            buf.vertex(matrix, 0, 0, 0).uv(0f, 0f).color(intensity, intensity, intensity, 1f).endVertex();
            buf.vertex(matrix, 0, h, 0).uv(0f, 1f).color(intensity, intensity, intensity, 1f).endVertex();
            buf.vertex(matrix, w, h, 0).uv(1f, 1f).color(intensity, intensity, intensity, 1f).endVertex();
            buf.vertex(matrix, w, 0, 0).uv(1f, 0f).color(intensity, intensity, intensity, 1f).endVertex();
            tesselator.end();

            if (tunnelIntensity > 0f) {
                buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                buf.vertex(matrix, 0, 0, 0).uv(0f, 0f).color(tunnelIntensity, tunnelIntensity, tunnelIntensity, 1f).endVertex();
                buf.vertex(matrix, 0, h, 0).uv(0f, 1f).color(tunnelIntensity, tunnelIntensity, tunnelIntensity, 1f).endVertex();
                buf.vertex(matrix, w, h, 0).uv(1f, 1f).color(tunnelIntensity, tunnelIntensity, tunnelIntensity, 1f).endVertex();
                buf.vertex(matrix, w, 0, 0).uv(1f, 0f).color(tunnelIntensity, tunnelIntensity, tunnelIntensity, 1f).endVertex();
                tesselator.end();
            }

            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        });
    }

    private void registerTreeDebugReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(SifPackets.TREE_DEBUG_SYNC, (client, handler, buf, responseSender) -> {
            int treeCount = buf.readInt();
            List<BlockPos> trees = new ArrayList<>(treeCount);
            for (int i = 0; i < treeCount; i++) trees.add(buf.readBlockPos());

            int infectedCount = buf.readInt();
            List<BlockPos> infected = new ArrayList<>(infectedCount);
            for (int i = 0; i < infectedCount; i++) infected.add(buf.readBlockPos());

            client.execute(() -> {
                debugActiveTrees.clear();
                debugActiveTrees.addAll(trees);
                debugInfectedBlocks.clear();
                debugInfectedBlocks.addAll(infected);
            });
        });
    }

    /**
     * Renders a textured shadow quad flat on the ground at worldPos.
     *
     * - getPosition(partialTick) for smooth interpolation between ticks
     * - depthTest on so the shadow is occluded by geometry in front of it
     * - depthMask false so the shadow doesn't write to depth (avoids z-fighting with ground)
     */
    private void renderBlobShadow(PoseStack matrices, Vec3 worldPos, Vec3 cameraPos, float radius, float alpha) {
        double x = worldPos.x - cameraPos.x;
        double y = worldPos.y - cameraPos.y + SHADOW_Y_OFFSET;
        double z = worldPos.z - cameraPos.z;

        matrices.pushPose();
        matrices.translate(x, y, z);

        var positionMatrix = matrices.last().pose();

        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, SHADOW_TEXTURE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);

        buffer.vertex(positionMatrix, -radius, 0, -radius).uv(0f, 0f).color(1f, 1f, 1f, alpha).endVertex();
        buffer.vertex(positionMatrix, -radius, 0,  radius).uv(0f, 1f).color(1f, 1f, 1f, alpha).endVertex();
        buffer.vertex(positionMatrix,  radius, 0,  radius).uv(1f, 1f).color(1f, 1f, 1f, alpha).endVertex();
        buffer.vertex(positionMatrix,  radius, 0, -radius).uv(1f, 0f).color(1f, 1f, 1f, alpha).endVertex();

        tesselator.end();

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();

        matrices.popPose();
    }
}
