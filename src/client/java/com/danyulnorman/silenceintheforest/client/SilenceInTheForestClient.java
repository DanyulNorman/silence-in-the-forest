package com.danyulnorman.silenceintheforest.client;

import com.danyulnorman.silenceintheforest.SifConfig;
import com.danyulnorman.silenceintheforest.SifEntities;
import com.danyulnorman.silenceintheforest.SifPackets;
import com.danyulnorman.silenceintheforest.SilenceInTheForest;
import com.danyulnorman.silenceintheforest.client.render.ShadowCompanionRenderer;
import com.danyulnorman.silenceintheforest.client.render.VashtaShadowRenderer;
import com.danyulnorman.silenceintheforest.entity.ShadowCompanionEntity;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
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

    private static final float SECOND_SHADOW_ROTATION_LAG = 0.06f;
    private static final float SECOND_SHADOW_YAW_SKEW     = 0f;

    private static final float VIGNETTE_INTENSITY_END = 0.97f;
    private static final float VIGNETTE_TUNNEL_MAX    = 0.7f;

    // Synced from server via MARK_SYNC packet
    private final Set<UUID>    markedPlayers   = new HashSet<>();
    private final Map<UUID, Float>               laggedYaws       = new HashMap<>();
    private final Map<UUID, ShadowCompanionEntity> shadowCompanions = new HashMap<>();
    private int nextCompanionId = -2_000_000_000;
    private final Map<UUID, Float> remainingSeconds = new HashMap<>();
    private final Map<UUID, Long>  lastSyncMs       = new HashMap<>();

    // Debug tree positions (populated only when SifConfig.DEBUG_TREES is on)
    private final List<BlockPos> debugActiveTrees   = new ArrayList<>();
    private final List<BlockPos> debugInfectedBlocks = new ArrayList<>();

    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(SifEntities.VASHTA_SHADOW,    VashtaShadowRenderer::new);
        EntityRendererRegistry.register(SifEntities.SHADOW_COMPANION, ShadowCompanionRenderer::new);
        registerPacketReceiver();
        registerTreeDebugReceiver();
        registerWorldRenderer();
        registerHudRenderer();
    }

    private void registerPacketReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(SifPackets.MarkSyncPayload.TYPE, (payload, context) -> {
            Map<UUID, Float> receivedRemaining = payload.playerData();
            context.client().execute(() -> {
                Minecraft client = context.client();
                long now = System.currentTimeMillis();
                Set<UUID> received = receivedRemaining.keySet();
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
                receivedRemaining.forEach((uuid, rem) -> {
                    remainingSeconds.put(uuid, rem);
                    lastSyncMs.put(uuid, now);
                });
            });
        });
    }

    private void registerWorldRenderer() {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            Minecraft client = Minecraft.getInstance();
            if (client.level == null) return;

            Vec3 cameraPos = context.levelState().cameraRenderState.pos;
            float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);

            for (Player player : client.level.players()) {
                UUID uuid = player.getUUID();
                if (!markedPlayers.contains(uuid)) continue;

                Vec3 playerPos = player.getPosition(partialTick);
                float actualYaw    = Mth.lerp(partialTick, player.yRotO, player.getYRot());
                float actualYawRad = (float) Math.toRadians(actualYaw);
                double sideX = Math.cos(actualYawRad) * SifConfig.DEBUG_SHADOW_DISTANCE;
                double sideZ = Math.sin(actualYawRad) * SifConfig.DEBUG_SHADOW_DISTANCE;
                Vec3 lagged = new Vec3(playerPos.x + sideX, playerPos.y, playerPos.z + sideZ);

                float targetYaw  = actualYaw + SECOND_SHADOW_YAW_SKEW;
                float currentYaw = laggedYaws.getOrDefault(uuid, targetYaw);
                float laggedYaw  = currentYaw + Mth.wrapDegrees(targetYaw - currentYaw) * SECOND_SHADOW_ROTATION_LAG;
                laggedYaws.put(uuid, laggedYaw);

                ShadowCompanionEntity companion = shadowCompanions.get(uuid);

                if (companion != null && (companion.isRemoved() || companion.level() != client.level)) {
                    shadowCompanions.remove(uuid);
                    if (!companion.isRemoved()) companion.discard();
                    companion = null;
                }
                if (companion == null) {
                    try {
                        companion = SifEntities.SHADOW_COMPANION.create(client.level, EntitySpawnReason.LOAD);
                        companion.setPos(lagged.x, lagged.y, lagged.z);
                        companion.setYRot(laggedYaw);
                        companion.trackedPlayerUUID = uuid;
                        companion.setId(nextCompanionId--);
                        client.level.addEntity(companion);
                        shadowCompanions.put(uuid, companion);
                    } catch (Exception e) {
                        companion = null;
                    }
                }
                if (companion != null) {
                    companion.pushPosition(lagged, laggedYaw);
                }
            }

            // Debug outlines — LevelRenderer.renderLineBox removed in 26.1.2; TODO: restore
            // if (SifConfig.DEBUG_TREES && !debugActiveTrees.isEmpty()) { ... }
        });
    }

    private void registerHudRenderer() {
        Identifier hudId = Identifier.fromNamespaceAndPath(SilenceInTheForest.MOD_ID, "vignette");
        HudElementRegistry.addLast(hudId, (graphicsExtractor, deltaTracker) -> {
            Minecraft client = Minecraft.getInstance();
            if (client.player == null || !markedPlayers.contains(client.player.getUUID())) return;

            int w = client.getWindow().getGuiScaledWidth();
            int h = client.getWindow().getGuiScaledHeight();

            UUID localUUID = client.player.getUUID();
            Float lastRemaining = remainingSeconds.get(localUUID);
            Long  lastSync      = lastSyncMs.get(localUUID);
            float progress;
            if (lastRemaining != null && lastSync != null) {
                float elapsedSinceSync = (System.currentTimeMillis() - lastSync) / 1000f;
                float currentRemaining = Math.max(0f, lastRemaining - elapsedSinceSync);
                progress = Math.min(1f - currentRemaining / SifConfig.COUNTDOWN_SECONDS, 1f);
            } else {
                progress = 0f;
            }

            float intensity = (float) Math.sqrt(progress) * VIGNETTE_INTENSITY_END;
            float tunnelIntensity = progress > 0.5f
                    ? Mth.lerp((progress - 0.5f) * 2f, 0f, VIGNETTE_TUNNEL_MAX)
                    : 0f;

            // Alpha-black fill approximates multiply-blend vignette darkening.
            // Capped at 80% alpha so the centre stays readable; loses the radial
            // gradient that the old vignette.png texture provided — TODO improve.
            if (intensity > 0f) {
                int alpha = Math.min(204, (int)(intensity * 204));
                graphicsExtractor.fill(0, 0, w, h, alpha << 24);
            }
            if (tunnelIntensity > 0f) {
                int alpha = Math.min(178, (int)(tunnelIntensity * 178));
                graphicsExtractor.fill(0, 0, w, h, alpha << 24);
            }

            // Static noise pass removed — Tesselator/RenderSystem API changed.
            // TODO: re-enable once render pipeline for custom HUD quads is ported.
        });
    }

    private void registerTreeDebugReceiver() {
        ClientPlayNetworking.registerGlobalReceiver(SifPackets.TreeDebugSyncPayload.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                debugActiveTrees.clear();
                debugActiveTrees.addAll(payload.trees());
                debugInfectedBlocks.clear();
                debugInfectedBlocks.addAll(payload.infected());
            });
        });
    }
}
