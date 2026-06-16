package com.danyulnorman.silenceintheforest.client.render;

import com.danyulnorman.silenceintheforest.entity.ShadowCompanionEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * Renders a full, motionless player model standing upright but leaned sideways at the
 * feet, oriented relative to the entity's own facing direction (driven by the
 * companion's lagged + skewed yaw — see SilenceInTheForestClient), through
 * RenderType.entityTranslucent with alpha forced to 0. A zero-alpha translucent quad
 * is invisible in the color pass yet still writes real depth-buffer geometry, which a
 * shaderpack's shadow pass (Iris) re-renders and casts a proper shadow from. Staying
 * upright (rather than laid flat) keeps the cast shadow a proper sun-driven length;
 * leaning sideways rather than forward/back keeps the body out of the one specific path
 * (directly behind the player) where it could occlude a low sun and shade the player's
 * own model. The yaw skew further keeps the cast silhouette from matching the player's
 * own shadow shape.
 */
public class ShadowCompanionRenderer extends EntityRenderer<ShadowCompanionEntity> {

    private static final ResourceLocation SKIN_TEXTURE = DefaultPlayerSkin.getDefaultSkin();

    // Lean sideways from the feet (pivot point is the entity's own origin, at ground
    // level) rather than forward/back, so the body stays upright enough to cast a
    // normal-length shadow while still reading as subtly, consistently wrong. Kept small —
    // at 30 degrees the lean itself visibly shortened the cast shadow (cos(30) ~= 0.87 of
    // full height) and, at sun angles aligned with the lean axis, made it look paper-thin.
    // The yaw skew (see SilenceInTheForestClient.SECOND_SHADOW_YAW_SKEW) does the bulk of
    // the "always a different angle than the player" work without that cost — this tilt is
    // just enough to keep the silhouette from ever being a clean duplicate.
    private static final float SIDE_TILT_DEGREES = 10f;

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
        poseStack.mulPose(Axis.ZP.rotationDegrees(SIDE_TILT_DEGREES));
        poseStack.scale(-1.0f, -1.0f, 1.0f);
        poseStack.translate(0.0, -1.5010000467300415, 0.0);

        VertexConsumer consumer = buffer.getBuffer(RenderType.entityTranslucent(SKIN_TEXTURE));
        model.renderToBuffer(poseStack, consumer, packedLight, OverlayTexture.NO_OVERLAY, 0f, 0f, 0f, 0f);

        poseStack.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(ShadowCompanionEntity entity) {
        return SKIN_TEXTURE;
    }
}