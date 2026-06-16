package com.danyulnorman.silenceintheforest.client;

import com.danyulnorman.silenceintheforest.PresenceTracker;
import com.danyulnorman.silenceintheforest.SifConfig;
import com.danyulnorman.silenceintheforest.SifEntities;
import com.danyulnorman.silenceintheforest.SifPackets;
import com.danyulnorman.silenceintheforest.client.render.ShadowCompanionRenderer;
import com.danyulnorman.silenceintheforest.client.render.VashtaShadowRenderer;
import com.danyulnorman.silenceintheforest.entity.ShadowCompanionEntity;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.texture.DynamicTexture;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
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
    // Lerp factor per frame for the companion's facing — lower = more lag, creepier
    // catch-up as the player turns. Position itself tracks the player exactly (plus the
    // fixed side offset below), no positional lag.
    private static final float SECOND_SHADOW_ROTATION_LAG = 0.06f;
    // Fixed sideways offset (perpendicular to the player's real facing) from the player's
    // exact position. Needed for two reasons: (1) RenderType.entityTranslucent writes real
    // depth even at alpha=0 — sitting exactly on top of the player pollutes the depth buffer
    // under the player's own translucent skin overlay and under water, causing visible
    // "see-through" holes; (2) under a shaderpack, a companion at the exact same spot casts
    // a shadow nearly coincident with the player's real one, making the two hard to tell apart.
    private static final double SECOND_SHADOW_SIDE_OFFSET = 0.4;
    // Fixed offset from the player's actual facing — without this, a laid-down companion
    // facing exactly the same way as the player casts a shadow shaped just like a plain
    // duplicate of the player's own. Skewing it keeps the second shadow's silhouette
    // visibly wrong/different no matter which way the player turns.
    private static final float SECOND_SHADOW_YAW_SKEW = 35f;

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
    // Per-player lagged facing (degrees) for the second shadow's companion entity
    private final Map<UUID, Float> laggedYaws = new HashMap<>();
    // Per-player client-only companion entity that vanilla/shaderpack shadow rendering draws under
    private final Map<UUID, ShadowCompanionEntity> shadowCompanions = new HashMap<>();
    // Negative, decrementing IDs so these never collide with server-assigned (non-negative) entity IDs
    private int nextCompanionId = -2_000_000_000;
    // Server-authoritative remaining countdown seconds per player (updated every MARK_SYNC)
    private final Map<UUID, Float> remainingSeconds = new HashMap<>();
    // Wall-clock ms when each remainingSeconds entry was last received
    private final Map<UUID, Long> lastSyncMs = new HashMap<>();

    // Synced from server via TREE_DEBUG_SYNC packet (only populated when SifConfig.DEBUG_TREES is on)
    private final List<BlockPos> debugActiveTrees = new ArrayList<>();
    private final List<BlockPos> debugInfectedBlocks = new ArrayList<>();

    // Edge static noise overlay
    private static final int   STATIC_SIZE             = 128;
    private static final int   STATIC_REFRESH_INTERVAL = 2;      // frames between GPU uploads
    private static final float STATIC_START_PROGRESS   = 0.4f;   // 40% elapsed before any static
    private static final float STATIC_FULL_PROGRESS    = 0.9f;   // 90% elapsed = max static
    private static final float STATIC_MAX_ALPHA        = 0.85f;

    private DynamicTexture    staticDynTexture;
    private ResourceLocation  staticTexId;
    private float[]           edgeWeights;                        // precomputed, STATIC_SIZE × STATIC_SIZE
    private final java.util.Random staticRng = new java.util.Random();
    private int hudFrame;

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(SifEntities.VASHTA_SHADOW, VashtaShadowRenderer::new);
        EntityRendererRegistry.register(SifEntities.SHADOW_COMPANION, ShadowCompanionRenderer::new);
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
                        .forEach(uuid -> {
                            laggedYaws.remove(uuid);
                            remainingSeconds.remove(uuid);
                            lastSyncMs.remove(uuid);
                            ShadowCompanionEntity companion = shadowCompanions.remove(uuid);
                            if (companion != null) {
                                companion.discard();
                                client.level.removeEntity(companion.getId(), Entity.RemovalReason.DISCARDED);
                            }
                        });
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

                // Position tracks the player's own spot exactly, no positional lag, plus a
                // fixed sideways offset (perpendicular to the player's real facing) so the
                // companion never sits exactly on top of the player.
                Vec3 playerPos = player.getPosition(partialTick);
                float actualYaw = Mth.lerp(partialTick, player.yRotO, player.getYRot());
                float actualYawRad = (float) Math.toRadians(actualYaw);
                double sideX = Math.cos(actualYawRad) * SECOND_SHADOW_SIDE_OFFSET;
                double sideZ = Math.sin(actualYawRad) * SECOND_SHADOW_SIDE_OFFSET;
                Vec3 lagged = new Vec3(playerPos.x + sideX, playerPos.y, playerPos.z + sideZ);

                // Facing lags behind the player's actual yaw (plus a fixed skew) — lerp toward
                // it each frame (wrap-safe) so the companion turns to match but always a little
                // late and at a different angle, catching up on turns without ever lining up.
                float targetYaw = actualYaw + SECOND_SHADOW_YAW_SKEW;
                float currentYaw = laggedYaws.getOrDefault(uuid, targetYaw);
                float laggedYaw = currentYaw + Mth.wrapDegrees(targetYaw - currentYaw) * SECOND_SHADOW_ROTATION_LAG;
                laggedYaws.put(uuid, laggedYaw);

                ShadowCompanionEntity companion = shadowCompanions.get(uuid);

                if (!IrisCompat.isShaderPackActive()) {
                    // The model-shaped companion only pays off under a shaderpack's shadow
                    // pass — vanilla has no dynamic shadow system to show it off, and its
                    // zero-alpha geometry still writes real depth, which pollutes the depth
                    // buffer under water/translucent overlays (visible holes/cutouts). Checked
                    // live (not just "is Iris installed") since toggling a shaderpack off
                    // in-game doesn't unload the Iris mod itself.
                    if (companion != null) {
                        shadowCompanions.remove(uuid);
                        if (!companion.isRemoved()) companion.discard();
                    }
                    renderBlobShadow(matrices, lagged, cameraPos, SECOND_SHADOW_RADIUS, SECOND_SHADOW_ALPHA);
                    continue;
                }

                if (companion != null && (companion.isRemoved() || companion.level() != client.level)) {
                    shadowCompanions.remove(uuid);
                    // Stale reference (dimension change, or removed elsewhere) — discard()
                    // marks it dead so the owning level's own tick sweep untracks it.
                    if (!companion.isRemoved()) companion.discard();
                    companion = null;
                }
                if (companion == null) {
                    try {
                        companion = SifEntities.SHADOW_COMPANION.create(client.level);
                        companion.setPos(lagged.x, lagged.y, lagged.z);
                        companion.setYRot(laggedYaw);
                        companion.setId(nextCompanionId--);
                        client.level.putNonPlayerEntity(companion.getId(), companion);
                        shadowCompanions.put(uuid, companion);
                    } catch (Exception e) {
                        companion = null;
                    }
                }
                if (companion != null) {
                    companion.setTarget(lagged);
                    companion.setTargetYaw(laggedYaw);
                } else {
                    // Entity creation failed — fall back to the manual draw for this frame.
                    renderBlobShadow(matrices, lagged, cameraPos, SECOND_SHADOW_RADIUS, SECOND_SHADOW_ALPHA);
                }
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

            // --- Edge static noise pass ---
            // Ramps from 0 at STATIC_START_PROGRESS to 1 at STATIC_FULL_PROGRESS
            float staticIntensity = progress >= STATIC_START_PROGRESS
                    ? Mth.clamp((progress - STATIC_START_PROGRESS)
                            / (STATIC_FULL_PROGRESS - STATIC_START_PROGRESS), 0f, 1f)
                    : 0f;
            if (staticIntensity > 0.01f) {
                if (staticDynTexture == null) initStaticTexture(client);
                if (++hudFrame % STATIC_REFRESH_INTERVAL == 0) refreshStaticTexture(staticIntensity);
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                RenderSystem.enableBlend();
                RenderSystem.blendFunc(
                        GlStateManager.SourceFactor.SRC_ALPHA,
                        GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
                RenderSystem.setShaderTexture(0, staticTexId);
                buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                buf.vertex(matrix, 0, 0, 0).uv(0f, 0f).color(1f, 1f, 1f, 1f).endVertex();
                buf.vertex(matrix, 0, h, 0).uv(0f, 1f).color(1f, 1f, 1f, 1f).endVertex();
                buf.vertex(matrix, w, h, 0).uv(1f, 1f).color(1f, 1f, 1f, 1f).endVertex();
                buf.vertex(matrix, w, 0, 0).uv(1f, 0f).color(1f, 1f, 1f, 1f).endVertex();
                tesselator.end();
                RenderSystem.defaultBlendFunc();
                RenderSystem.disableBlend();
                RenderSystem.depthMask(true);
                RenderSystem.enableDepthTest();
            }
        });
    }

    private void initStaticTexture(Minecraft mc) {
        NativeImage img = new NativeImage(NativeImage.Format.RGBA, STATIC_SIZE, STATIC_SIZE, false);
        img.fillRect(0, 0, STATIC_SIZE, STATIC_SIZE, 0);
        edgeWeights = new float[STATIC_SIZE * STATIC_SIZE];
        for (int py = 0; py < STATIC_SIZE; py++) {
            for (int px = 0; px < STATIC_SIZE; px++) {
                float ex = Math.abs((float) px / (STATIC_SIZE - 1) * 2f - 1f);
                float ey = Math.abs((float) py / (STATIC_SIZE - 1) * 2f - 1f);
                // Radial (Euclidean) distance: 0 at centre, grows smoothly outward —
                // stretched onto the screen quad this becomes an ellipse, not a square ring.
                // Inner ~45% of screen is fully transparent; ramps to full near the corners.
                float dist = (float) Math.sqrt(ex * ex + ey * ey);
                float w = Mth.clamp((dist - 0.45f) / 0.55f, 0f, 1f);
                edgeWeights[py * STATIC_SIZE + px] = w * w;
            }
        }
        staticDynTexture = new DynamicTexture(img);
        staticTexId = mc.getTextureManager().register("sif_edge_static", staticDynTexture);
    }

    private void refreshStaticTexture(float intensity) {
        NativeImage img = staticDynTexture.getPixels();
        if (img == null) return;
        for (int py = 0; py < STATIC_SIZE; py++) {
            for (int px = 0; px < STATIC_SIZE; px++) {
                float w = edgeWeights[py * STATIC_SIZE + px] * intensity;
                int color;
                if (w > 0.01f && staticRng.nextFloat() < w * 0.65f) {
                    int bright = 170 + staticRng.nextInt(86);   // 170–255: mix of gray and white flickers
                    int alpha  = Math.min(255, (int)(w * STATIC_MAX_ALPHA * 255));
                    // NativeImage stores ABGR: alpha high byte, then B, G, R (for grayscale B=G=R=bright)
                    color = (alpha << 24) | (bright << 16) | (bright << 8) | bright;
                } else {
                    color = 0; // transparent
                }
                img.setPixelRGBA(px, py, color);
            }
        }
        staticDynTexture.upload();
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

    /**
     * Soft, dependency-free runtime check for whether a shaderpack is actively selected in
     * Iris (not just whether the Iris mod is installed) — toggling a pack on/off in-game
     * doesn't unload Iris, so {@code FabricLoader.isModLoaded("iris")} alone never reflects
     * that change. Resolved once via reflection against Iris's public compat API so this mod
     * carries no compile-time or runtime dependency on Iris being present.
     */
    private static final class IrisCompat {
        private static final Object API_INSTANCE;
        private static final java.lang.reflect.Method IS_SHADER_PACK_IN_USE;

        static {
            Object instance = null;
            java.lang.reflect.Method method = null;
            try {
                Class<?> apiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                instance = apiClass.getMethod("getInstance").invoke(null);
                method = apiClass.getMethod("isShaderPackInUse");
            } catch (Throwable ignored) {
                // Iris not installed, or its API shape changed — treat as "no shaderpack".
            }
            API_INSTANCE = instance;
            IS_SHADER_PACK_IN_USE = method;
        }

        static boolean isShaderPackActive() {
            if (API_INSTANCE == null || IS_SHADER_PACK_IN_USE == null) return false;
            try {
                return (Boolean) IS_SHADER_PACK_IN_USE.invoke(API_INSTANCE);
            } catch (Throwable t) {
                return false;
            }
        }
    }
}
