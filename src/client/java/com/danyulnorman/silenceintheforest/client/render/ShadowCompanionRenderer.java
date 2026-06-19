package com.danyulnorman.silenceintheforest.client.render;

import com.danyulnorman.silenceintheforest.entity.ShadowCompanionEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * No-op renderer — draws nothing visible. The entity's shadowRadius drives the vanilla
 * flat-blob shadow (and any shaderpack's shadow map), which is the sole visual output.
 */
public class ShadowCompanionRenderer extends EntityRenderer<ShadowCompanionEntity, EntityRenderState> {

    public ShadowCompanionRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.5f;
        this.shadowStrength = 0.5f;
    }

    @Override
    public EntityRenderState createRenderState() {
        return new EntityRenderState();
    }

    @Override
    public void submit(EntityRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState cameraState) {
        super.submit(state, poseStack, collector, cameraState);
    }
}
