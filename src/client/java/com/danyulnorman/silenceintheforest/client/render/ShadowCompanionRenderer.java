package com.danyulnorman.silenceintheforest.client.render;

import com.danyulnorman.silenceintheforest.SifConfig;
import com.danyulnorman.silenceintheforest.entity.ShadowCompanionEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Renders a full, motionless player model standing upright, oriented to the companion's
 * lagged yaw (see SilenceInTheForestClient), through RenderType.entityTranslucent with
 * alpha forced to 0. A zero-alpha translucent model is invisible in the colour pass yet
 * still writes real depth-buffer geometry, which a shaderpack's shadow pass (Iris)
 * re-renders to cast a proper player-shaped shadow alongside the real one.
 */
public class ShadowCompanionRenderer extends EntityRenderer<ShadowCompanionEntity> {

    private static final ResourceLocation SKIN_TEXTURE = DefaultPlayerSkin.getDefaultSkin();


    // Type parameter is never exercised (renderToBuffer doesn't touch it) — LivingEntity
    // just satisfies PlayerModel's bound since our companion entity isn't one.
    private final PlayerModel<LivingEntity> model;

    public ShadowCompanionRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false);
        // Keep the vanilla flat-blob shadow too — harmless when no shaderpack is active.
        this.shadowRadius = 0.5f;
        this.shadowStrength = 0.5f;
    }

    @Override
    public void render(ShadowCompanionEntity entity, float entityYaw, float partialTicks,
                        PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        poseStack.pushPose();
        // Establish facing first (same convention LivingEntityRenderer uses), then tilt around
        // the entity's own local Z axis so the sideways lean follows wherever it's facing.
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entityYaw));
        poseStack.mulPose(Axis.ZP.rotationDegrees(SifConfig.DEBUG_SHADOW_TILT));
        poseStack.scale(-0.9375f, -0.9375f, 0.9375f);
        poseStack.translate(0.0, -1.5010000467300415, 0.0);

        model.young = false;

        // Mirror the tracked player's limb animation so the shadow silhouette matches.
        if (entity.trackedPlayerUUID != null) {
            var level = Minecraft.getInstance().level;
            if (level != null) {
                Player player = level.getPlayerByUUID(entity.trackedPlayerUUID);
                if (player != null) {
                    float limbSwing       = player.walkAnimation.position(partialTicks);
                    float limbSwingAmount = player.walkAnimation.speed(partialTicks);
                    float ageInTicks      = (float) player.tickCount + partialTicks;
                    float bodyYaw  = Mth.rotLerp(partialTicks, player.yBodyRotO, player.yBodyRot);
                    float headYaw  = Mth.rotLerp(partialTicks, player.yHeadRotO, player.yHeadRot);
                    float netHeadYaw = headYaw - bodyYaw;
                    float headPitch  = Mth.lerp(partialTicks, player.xRotO, player.getXRot());
                    model.setupAnim(player, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
                }
            }
        }

        float rgba = SifConfig.DEBUG_SHADOW_VISIBLE ? 1f : 0f;
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(SKIN_TEXTURE));
        model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, rgba, rgba, rgba, rgba);

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowCompanionEntity entity) {
        return SKIN_TEXTURE;
    }
}