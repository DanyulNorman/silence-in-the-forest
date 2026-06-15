package com.danyulnorman.silenceintheforest.client.render;

import com.danyulnorman.silenceintheforest.entity.VashtaShadowEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

public class VashtaShadowRenderer extends HumanoidMobRenderer<VashtaShadowEntity, PlayerModel<VashtaShadowEntity>> {

    private static final ResourceLocation FALLBACK_SKIN =
            new ResourceLocation("minecraft", "textures/entity/player/wide/steve.png");
    private static final ResourceLocation SKULL_TEXTURE =
            new ResourceLocation("silence_in_the_forest", "textures/entity/vashta_shadow_skull.png");

    public VashtaShadowRenderer(EntityRendererProvider.Context context) {
        // false = standard (Steve) arm width; change to PLAYER_SLIM + true for Alex-width arms
        super(context, new PlayerModel<>(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        this.addLayer(new SkullHeadLayer(this));
    }

    @Override
    public ResourceLocation getTextureLocation(VashtaShadowEntity entity) {
        return entity.getPlayerUUID()
                .map(uuid -> {
                    var connection = Minecraft.getInstance().getConnection();
                    if (connection == null) return FALLBACK_SKIN;
                    PlayerInfo info = connection.getPlayerInfo(uuid);
                    return info != null ? info.getSkinLocation() : FALLBACK_SKIN;
                })
                .orElse(FALLBACK_SKIN);
    }

    @Override
    public void render(VashtaShadowEntity entity, float entityYaw, float partialTick,
                       PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        PlayerModel<VashtaShadowEntity> model = this.getModel();
        // Suppress both head layers so the skull layer owns the head geometry completely
        model.head.visible = false;
        model.hat.visible  = false;
        super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        model.head.visible = true;
        model.hat.visible  = true;
    }

    private static class SkullHeadLayer extends RenderLayer<VashtaShadowEntity, PlayerModel<VashtaShadowEntity>> {

        SkullHeadLayer(RenderLayerParent<VashtaShadowEntity, PlayerModel<VashtaShadowEntity>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
                           VashtaShadowEntity entity, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            PlayerModel<VashtaShadowEntity> model = getParentModel();

            // Base skull layer — inner head UV region of the skull skin
            model.head.visible = true;
            VertexConsumer base = bufferSource.getBuffer(RenderType.entityCutoutNoCull(SKULL_TEXTURE));
            model.head.render(poseStack, base, packedLight, OverlayTexture.NO_OVERLAY);
            model.head.visible = false;

            // Outer skull layer — hat UV region carries the eye socket / jaw gap transparency
            model.hat.visible = true;
            VertexConsumer outer = bufferSource.getBuffer(RenderType.entityTranslucentCull(SKULL_TEXTURE));
            model.hat.render(poseStack, outer, packedLight, OverlayTexture.NO_OVERLAY);
            model.hat.visible = false;
        }
    }
}
