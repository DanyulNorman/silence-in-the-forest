package com.danyulnorman.silenceintheforest.client.render;

import com.danyulnorman.silenceintheforest.entity.VashtaShadowEntity;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class VashtaShadowRenderer extends HumanoidMobRenderer<VashtaShadowEntity, PlayerModel<VashtaShadowEntity>> {

    private static final ResourceLocation FALLBACK_SKIN =
            new ResourceLocation("minecraft", "textures/entity/player/wide/steve.png");
    // Skull + bone limb art (head/hat/arm/leg UV boxes)
    private static final ResourceLocation SKULL_TEXTURE =
            new ResourceLocation("silence_in_the_forest", "textures/entity/vashta_shadow_skull.png");
    // Tattered cloth art in white/grey (jacket/sleeve/pants UV boxes) — tinted at
    // render time to reflect each dead player's actual outfit colours
    private static final ResourceLocation CLOTH_TEXTURE =
            new ResourceLocation("silence_in_the_forest", "textures/entity/vashta_shadow_cloth.png");

    // Resolved skin ResourceLocations keyed by player UUID.
    // ONLY populated via the SkinManager.registerSkins() callback, which fires after the
    // texture is fully downloaded and registered in the TextureManager. Never populated
    // from PlayerInfo.getSkinLocation() — that returns the default/placeholder skin during
    // the first few frames while the real skin is still downloading, and caching that
    // premature value would lock in Steve's appearance permanently for the session.
    // Identity-compared against FALLBACK_SKIN to detect "still loading" state.
    private static final ConcurrentHashMap<UUID, ResourceLocation> SKIN_CACHE = new ConcurrentHashMap<>();
    private static final Set<UUID> SKIN_PENDING = ConcurrentHashMap.newKeySet();

    /**
     * Returns the skin ResourceLocation for a given player UUID, or FALLBACK_SKIN while loading.
     *
     * Online fast path: cache whatever PlayerInfo.getSkinLocation() has right now — this is the
     * same location the vanilla tab list uses, so it works immediately when the player is in
     * session (the skin was already downloaded for the tab list). If it happens to still be a
     * loading placeholder (rare race on first frame), the registerSkins call below will fire its
     * callback once the real skin is ready, overwriting SKIN_CACHE and clearing TINT_CACHE so
     * both body texture and cloth tints re-resolve on the next render frame.
     *
     * Offline path (save reload, player not in current session): falls back to
     * fillProfileProperties → registerSkins, which uses Mojang's disk-cached profile data.
     */
    static ResourceLocation resolveSkin(UUID uuid, String playerName) {
        ResourceLocation cached = SKIN_CACHE.get(uuid);
        if (cached != null) return cached;

        Minecraft mc = Minecraft.getInstance();

        // Online fast path
        var conn = mc.getConnection();
        if (conn != null) {
            var info = conn.getPlayerInfo(uuid);
            if (info != null) {
                ResourceLocation loc = info.getSkinLocation();
                SKIN_CACHE.put(uuid, loc);
                // Also register via SkinManager so we self-correct if 'loc' was still a
                // loading placeholder — the callback overwrites SKIN_CACHE + clears TINT_CACHE.
                if (SKIN_PENDING.add(uuid)) {
                    mc.getSkinManager().registerSkins(info.getProfile(),
                        (type, l, tex) -> {
                            if (type == MinecraftProfileTexture.Type.SKIN) {
                                SKIN_CACHE.put(uuid, l);
                                TatteredLimbsLayer.TINT_CACHE.remove(uuid);
                            }
                        }, false);
                }
                return loc;
            }
        }

        // Offline path: async profile fetch (once per UUID per session)
        if (!playerName.isEmpty() && SKIN_PENDING.add(uuid)) {
            CompletableFuture.runAsync(() -> {
                try {
                    GameProfile filled = mc.getMinecraftSessionService()
                            .fillProfileProperties(new GameProfile(uuid, playerName), false);
                    mc.execute(() -> mc.getSkinManager().registerSkins(filled,
                            (type, loc, tex) -> {
                                if (type == MinecraftProfileTexture.Type.SKIN) {
                                    SKIN_CACHE.put(uuid, loc);
                                    TatteredLimbsLayer.TINT_CACHE.remove(uuid);
                                }
                            }, false));
                } catch (Exception e) {
                    SKIN_PENDING.remove(uuid); // allow retry on transient error
                }
            });
        }

        return FALLBACK_SKIN;
    }

    public VashtaShadowRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        this.addLayer(new SkullHeadLayer(this));
        this.addLayer(new TatteredLimbsLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(VashtaShadowEntity entity) {
        return entity.getPlayerUUID()
                .map(uuid -> resolveSkin(uuid, entity.getPlayerName()))
                .orElse(FALLBACK_SKIN);
    }

    @Override
    public void render(VashtaShadowEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        PlayerModel<VashtaShadowEntity> model = this.getModel();
        model.head.visible        = false;
        model.hat.visible         = false;
        model.leftArm.visible     = false;
        model.rightArm.visible    = false;
        model.leftLeg.visible     = false;
        model.rightLeg.visible    = false;
        model.jacket.visible      = false;
        model.leftSleeve.visible  = false;
        model.rightSleeve.visible = false;
        model.leftPants.visible   = false;
        model.rightPants.visible  = false;
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        model.head.visible        = true;
        model.hat.visible         = true;
        model.leftArm.visible     = true;
        model.rightArm.visible    = true;
        model.leftLeg.visible     = true;
        model.rightLeg.visible    = true;
        model.jacket.visible      = true;
        model.leftSleeve.visible  = true;
        model.rightSleeve.visible = true;
        model.leftPants.visible   = true;
        model.rightPants.visible  = true;
    }

    // -------------------------------------------------------------------------
    // Skull layer
    // -------------------------------------------------------------------------

    private static class SkullHeadLayer extends RenderLayer<VashtaShadowEntity, PlayerModel<VashtaShadowEntity>> {

        SkullHeadLayer(RenderLayerParent<VashtaShadowEntity, PlayerModel<VashtaShadowEntity>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                           VashtaShadowEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            PlayerModel<VashtaShadowEntity> model = getParentModel();

            model.head.visible = true;
            model.head.render(poseStack,
                    bufferSource.getBuffer(RenderType.entityCutoutNoCull(SKULL_TEXTURE)),
                    packedLight, OverlayTexture.NO_OVERLAY);
            model.head.visible = false;

            model.hat.visible = true;
            model.hat.render(poseStack,
                    bufferSource.getBuffer(RenderType.entityTranslucentCull(SKULL_TEXTURE)),
                    packedLight, OverlayTexture.NO_OVERLAY);
            model.hat.visible = false;
        }
    }

    // -------------------------------------------------------------------------
    // Tattered limbs layer — bone base + cloth overlay tinted by player skin
    // -------------------------------------------------------------------------

    private static class TatteredLimbsLayer extends RenderLayer<VashtaShadowEntity, PlayerModel<VashtaShadowEntity>> {

        // Per-UUID sampled outfit tints, float[9]:
        //   [0-2] sleeve RGB, [3-5] pants RGB, [6-8] jacket RGB — all in [0,1].
        // Only populated once the skin texture is confirmed on the GPU (null entry =
        // "not sampled yet or texture not ready" — retried each frame until it succeeds).
        private static final ConcurrentHashMap<UUID, float[]> TINT_CACHE = new ConcurrentHashMap<>();

        TatteredLimbsLayer(RenderLayerParent<VashtaShadowEntity, PlayerModel<VashtaShadowEntity>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                           VashtaShadowEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            PlayerModel<VashtaShadowEntity> model = getParentModel();

            // --- Bone base layer ---
            VertexConsumer bone = bufferSource.getBuffer(RenderType.entityCutoutNoCull(SKULL_TEXTURE));
            model.leftArm.visible  = true;
            model.rightArm.visible = true;
            model.leftLeg.visible  = true;
            model.rightLeg.visible = true;
            model.leftArm.render(poseStack, bone, packedLight, OverlayTexture.NO_OVERLAY);
            model.rightArm.render(poseStack, bone, packedLight, OverlayTexture.NO_OVERLAY);
            model.leftLeg.render(poseStack, bone, packedLight, OverlayTexture.NO_OVERLAY);
            model.rightLeg.render(poseStack, bone, packedLight, OverlayTexture.NO_OVERLAY);
            model.leftArm.visible  = false;
            model.rightArm.visible = false;
            model.leftLeg.visible  = false;
            model.rightLeg.visible = false;

            // --- Tattered cloth outer layer, tinted by dead player's outfit colour ---
            // Resolve per-region tints. Skin is already on the GPU from the super.render()
            // body draw above, so we read pixels back once via glGetTexImage and cache by UUID.
            // Each region checks the outer (second) skin layer first; if that's transparent
            // (empty on default/classic skins), falls back to the base layer colour.
            //   cached[0-2] = sleeve  (→ leftSleeve / rightSleeve)
            //   cached[3-5] = pants   (→ leftPants  / rightPants)
            //   cached[6-8] = jacket  (→ jacket)
            float[] sleeve = {1f,1f,1f}, pants = {1f,1f,1f}, jacket = {1f,1f,1f};
            entity.getPlayerUUID().ifPresent(uuid -> {
                float[] cached = TINT_CACHE.get(uuid);
                if (cached == null) {
                    ResourceLocation skinLoc = resolveSkin(uuid, entity.getPlayerName());
                    // Don't sample while the real skin is still loading — retry next frame
                    // rather than caching Steve's colours as the outfit tint.
                    if (skinLoc != FALLBACK_SKIN) {
                        cached = sampleTintFromGpu(skinLoc);
                        if (cached != null) TINT_CACHE.put(uuid, cached);
                        // null = GPU texture not uploaded yet — don't cache, retry next frame
                    }
                }
                if (cached != null) {
                    sleeve[0]=cached[0]; sleeve[1]=cached[1]; sleeve[2]=cached[2];
                    pants[0] =cached[3]; pants[1] =cached[4]; pants[2] =cached[5];
                    jacket[0]=cached[6]; jacket[1]=cached[7]; jacket[2]=cached[8];
                }
            });

            VertexConsumer cloth = bufferSource.getBuffer(RenderType.entityTranslucentCull(CLOTH_TEXTURE));
            model.jacket.visible      = true;
            model.leftSleeve.visible  = true;
            model.rightSleeve.visible = true;
            model.leftPants.visible   = true;
            model.rightPants.visible  = true;
            model.jacket.render(poseStack, cloth, packedLight, OverlayTexture.NO_OVERLAY,
                    jacket[0], jacket[1], jacket[2], 1f);
            model.leftSleeve.render(poseStack, cloth, packedLight, OverlayTexture.NO_OVERLAY,
                    sleeve[0], sleeve[1], sleeve[2], 1f);
            model.rightSleeve.render(poseStack, cloth, packedLight, OverlayTexture.NO_OVERLAY,
                    sleeve[0], sleeve[1], sleeve[2], 1f);
            model.leftPants.render(poseStack, cloth, packedLight, OverlayTexture.NO_OVERLAY,
                    pants[0], pants[1], pants[2], 1f);
            model.rightPants.render(poseStack, cloth, packedLight, OverlayTexture.NO_OVERLAY,
                    pants[0], pants[1], pants[2], 1f);
            model.jacket.visible      = false;
            model.leftSleeve.visible  = false;
            model.rightSleeve.visible = false;
            model.leftPants.visible   = false;
            model.rightPants.visible  = false;
        }

        /**
         * Reads the skin texture back from GPU and returns float[9]:
         *   [0-2] sleeve tint, [3-5] pants tint, [6-8] jacket tint.
         *
         * For each region the outer (second) skin layer is checked first. If those pixels
         * are fully transparent (default/classic skins with no jacket layer), falls back
         * to the base layer pixels for that region. Vanilla always converts legacy 64×32
         * skins to 64×64 before uploading, so the outer-layer rows are always present in
         * GPU memory — they're just zeroed/transparent when unused.
         *
         * Standard 64×64 skin UV front-face boxes used:
         *   Base:  right arm (44,20,4×12)  right leg (4,20,4×12)  body (20,20,8×12)
         *   Outer: right sleeve (44,36,4×12) right pants (4,36,4×12) jacket (20,36,8×12)
         */
        private static float[] sampleTintFromGpu(ResourceLocation skinLoc) {
            try {
                AbstractTexture tex = Minecraft.getInstance()
                        .getTextureManager().getTexture(skinLoc);

                int prevId = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
                GlStateManager._bindTexture(tex.getId());
                ByteBuffer buf = BufferUtils.createByteBuffer(64 * 64 * 4);
                GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
                GlStateManager._bindTexture(prevId);

                // For outer-layer regions: require ≥20% opaque coverage before trusting
                // the sample — a handful of dark border pixels in an otherwise-transparent
                // outer layer would otherwise skew the tint darker than the base shirt color.
                // Sleeve: outer right sleeve (48px → need 10) → base right arm
                float[] s = averageRegion(buf, 44, 36, 4, 12, 10);
                if (s == null) s = averageRegion(buf, 44, 20, 4, 12, 1);
                if (s == null) s = new float[]{1f, 1f, 1f};

                // Pants: outer right pants (48px → need 10) → base right leg
                float[] p = averageRegion(buf, 4, 36, 4, 12, 10);
                if (p == null) p = averageRegion(buf, 4, 20, 4, 12, 1);
                if (p == null) p = new float[]{1f, 1f, 1f};

                // Jacket: outer jacket front (96px → need 20) → base body torso front
                float[] j = averageRegion(buf, 20, 36, 8, 12, 20);
                if (j == null) j = averageRegion(buf, 20, 20, 8, 12, 1);
                if (j == null) j = new float[]{1f, 1f, 1f};

                return new float[]{s[0],s[1],s[2], p[0],p[1],p[2], j[0],j[1],j[2]};
            } catch (Exception e) {
                return null;
            }
        }

        /** Averages opaque pixels in a UV box. Returns null if fewer than minPixels are opaque. */
        private static float[] averageRegion(ByteBuffer buf, int x0, int y0, int w, int h, int minPixels) {
            long rSum = 0, gSum = 0, bSum = 0, count = 0;
            for (int y = y0; y < y0 + h; y++) {
                for (int x = x0; x < x0 + w; x++) {
                    int off = (y * 64 + x) * 4;
                    if ((buf.get(off + 3) & 0xFF) < 128) continue;
                    rSum += buf.get(off)     & 0xFF;
                    gSum += buf.get(off + 1) & 0xFF;
                    bSum += buf.get(off + 2) & 0xFF;
                    count++;
                }
            }
            return count >= minPixels
                    ? new float[]{rSum / (255f * count), gSum / (255f * count), bSum / (255f * count)}
                    : null;
        }
    }
}
