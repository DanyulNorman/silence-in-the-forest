package com.danyulnorman.silenceintheforest;

import com.danyulnorman.silenceintheforest.entity.VashtaShadowEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Zombie;

public class SifEntities {

    public static final EntityType<VashtaShadowEntity> VASHTA_SHADOW = EntityType.Builder
            .<VashtaShadowEntity>of(VashtaShadowEntity::new, MobCategory.MONSTER)
            .sized(0.6f, 1.95f)
            .build("vashta_shadow");

    public static void register() {
        Registry.register(BuiltInRegistries.ENTITY_TYPE,
                new ResourceLocation(SilenceInTheForest.MOD_ID, "vashta_shadow"),
                VASHTA_SHADOW);
        FabricDefaultAttributeRegistry.register(VASHTA_SHADOW, Zombie.createAttributes());
    }
}
