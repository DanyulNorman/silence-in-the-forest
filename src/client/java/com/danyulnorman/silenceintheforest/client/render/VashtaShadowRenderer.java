package com.danyulnorman.silenceintheforest.client.render;

import com.danyulnorman.silenceintheforest.entity.VashtaShadowEntity;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class VashtaShadowRenderer extends HumanoidMobRenderer<VashtaShadowEntity, AvatarRenderState, PlayerModel> {

    private static final Identifier FALLBACK_TEXTURE = DefaultPlayerSkin.getDefaultTexture();
    private static final Identifier SKULL_TEXTURE =
            Identifier.fromNamespaceAndPath("silence_in_the_forest", "textures/entity/vashta_shadow_skull.png");
    private static final Identifier CLOTH_TEXTURE =
            Identifier.fromNamespaceAndPath("silence_in_the_forest", "textures/entity/vashta_shadow_cloth.png");

    // Resolved PlayerSkin keyed by player UUID.
    private static final ConcurrentHashMap<UUID, PlayerSkin> SKIN_CACHE = new ConcurrentHashMap<>();
    private static final Set<UUID> SKIN_PENDING = ConcurrentHashMap.newKeySet();

    static PlayerSkin resolveSkin(UUID uuid, String playerName) {
        PlayerSkin cached = SKIN_CACHE.get(uuid);
        if (cached != null) return cached;

        Minecraft mc = Minecraft.getInstance();

        var conn = mc.getConnection();
        if (conn != null) {
            PlayerInfo info = conn.getPlayerInfo(uuid);
            if (info != null) {
                PlayerSkin skin = info.getSkin();
                SKIN_CACHE.put(uuid, skin);
                return skin;
            }
        }

        // Offline async path
        if (!playerName.isEmpty() && SKIN_PENDING.add(uuid)) {
            mc.getSkinManager().get(new GameProfile(uuid, playerName)).thenAccept(optSkin -> {
                optSkin.ifPresent(skin -> {
                    SKIN_CACHE.put(uuid, skin);
                    SKIN_PENDING.remove(uuid);
                });
            });
        }

        return DefaultPlayerSkin.get(uuid);
    }

    public VashtaShadowRenderer(EntityRendererProvider.Context context) {
        super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5f);
        this.addLayer(new SkullHeadLayer(this));
        this.addLayer(new TatteredLimbsLayer(this));
    }

    @Override
    public AvatarRenderState createRenderState() {
        return new AvatarRenderState();
    }

    @Override
    public void extractRenderState(VashtaShadowEntity entity, AvatarRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.skin = entity.getPlayerUUID()
                .map(uuid -> resolveSkin(uuid, entity.getPlayerName()))
                .orElse(DefaultPlayerSkin.get(entity.getUUID()));
    }

    @Override
    public Identifier getTextureLocation(AvatarRenderState state) {
        return state.skin != null ? state.skin.body().texturePath() : FALLBACK_TEXTURE;
    }

    @Override
    public void submit(AvatarRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState cameraState) {
        PlayerModel model = this.getModel();
        // Hide parts handled by layers; super.submit() renders only the torso/body.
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
        super.submit(state, poseStack, collector, cameraState);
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

    private static class SkullHeadLayer extends RenderLayer<AvatarRenderState, PlayerModel> {

        SkullHeadLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
                           AvatarRenderState state, float walkAnimPos, float walkAnimSpeed) {
            PlayerModel model = getParentModel();

            model.head.visible = true;
            collector.submitCustomGeometry(poseStack,
                    RenderTypes.entityCutout(SKULL_TEXTURE),
                    (capturedPose, vc) -> {
                        PoseStack ps = new PoseStack();
                        ps.last().set(capturedPose);
                        model.head.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                    });
            model.head.visible = false;

            model.hat.visible = true;
            collector.submitCustomGeometry(poseStack,
                    RenderTypes.entityTranslucent(SKULL_TEXTURE),
                    (capturedPose, vc) -> {
                        PoseStack ps = new PoseStack();
                        ps.last().set(capturedPose);
                        model.hat.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                    });
            model.hat.visible = false;
        }
    }

    // -------------------------------------------------------------------------
    // Tattered limbs layer
    // -------------------------------------------------------------------------

    private static class TatteredLimbsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {

        TatteredLimbsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords,
                           AvatarRenderState state, float walkAnimPos, float walkAnimSpeed) {
            PlayerModel model = getParentModel();

            // Bone base — arms and legs with skull texture
            model.leftArm.visible  = true;
            model.rightArm.visible = true;
            model.leftLeg.visible  = true;
            model.rightLeg.visible = true;
            collector.submitCustomGeometry(poseStack,
                    RenderTypes.entityCutout(SKULL_TEXTURE),
                    (capturedPose, vc) -> {
                        PoseStack ps = new PoseStack();
                        ps.last().set(capturedPose);
                        model.leftArm.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                        model.rightArm.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                        model.leftLeg.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                        model.rightLeg.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                    });
            model.leftArm.visible  = false;
            model.rightArm.visible = false;
            model.leftLeg.visible  = false;
            model.rightLeg.visible = false;

            // Cloth overlay — outfit colour tinting not yet ported to 26.1.2
            // (ModelPart.render() no longer accepts RGBA params; GPU readback API changed)
            model.jacket.visible      = true;
            model.leftSleeve.visible  = true;
            model.rightSleeve.visible = true;
            model.leftPants.visible   = true;
            model.rightPants.visible  = true;
            collector.submitCustomGeometry(poseStack,
                    RenderTypes.entityTranslucent(CLOTH_TEXTURE),
                    (capturedPose, vc) -> {
                        PoseStack ps = new PoseStack();
                        ps.last().set(capturedPose);
                        model.jacket.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                        model.leftSleeve.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                        model.rightSleeve.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                        model.leftPants.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                        model.rightPants.render(ps, vc, lightCoords, OverlayTexture.NO_OVERLAY);
                    });
            model.jacket.visible      = false;
            model.leftSleeve.visible  = false;
            model.rightSleeve.visible = false;
            model.leftPants.visible   = false;
            model.rightPants.visible  = false;
        }
    }
}
