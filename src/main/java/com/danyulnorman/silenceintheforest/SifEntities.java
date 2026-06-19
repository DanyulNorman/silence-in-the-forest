package com.danyulnorman.silenceintheforest;

import com.danyulnorman.silenceintheforest.entity.ShadowCompanionEntity;
import com.danyulnorman.silenceintheforest.entity.VashtaShadowEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.zombie.Zombie;

public class SifEntities {

    public static final EntityType<VashtaShadowEntity> VASHTA_SHADOW = EntityType.Builder
            .<VashtaShadowEntity>of(VashtaShadowEntity::new, MobCategory.MONSTER)
            .sized(0.6f, 1.95f)
            .build(ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(SilenceInTheForest.MOD_ID, "vashta_shadow")));

    // Client-only, never spawned by the server — used purely so vanilla/shaderpack
    // entity-shadow rendering can draw the "second shadow" trailing a marked player.
    public static final EntityType<ShadowCompanionEntity> SHADOW_COMPANION = EntityType.Builder
            .<ShadowCompanionEntity>of(ShadowCompanionEntity::new, MobCategory.MISC)
            .sized(0.6f, 1.8f)
            .noSave()
            .build(ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(SilenceInTheForest.MOD_ID, "shadow_companion")));

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(SilenceInTheForest.MOD_ID, "vashta_shadow"),
                VASHTA_SHADOW);
        FabricDefaultAttributeRegistry.register(VASHTA_SHADOW, Zombie.createAttributes());

        Registry.register(BuiltInRegistries.ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(SilenceInTheForest.MOD_ID, "shadow_companion"),
                SHADOW_COMPANION);
    }
}
