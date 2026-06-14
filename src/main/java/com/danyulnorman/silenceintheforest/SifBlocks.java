package com.danyulnorman.silenceintheforest;

import com.danyulnorman.silenceintheforest.block.InfectedOakLog;
import com.danyulnorman.silenceintheforest.block.InfectedOakLogHatched;
import com.danyulnorman.silenceintheforest.block.InfectedOakPlanks;
import com.danyulnorman.silenceintheforest.block.InfectedOakPlanksHatched;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

public class SifBlocks {
    public static final RotatedPillarBlock INFECTED_OAK_LOG = new InfectedOakLog(
            BlockBehaviour.Properties.copy(Blocks.OAK_LOG));

    public static final Block INFECTED_OAK_PLANKS = new InfectedOakPlanks(
            BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS));

    public static final RotatedPillarBlock INFECTED_OAK_LOG_HATCHED = new InfectedOakLogHatched(
            BlockBehaviour.Properties.copy(Blocks.OAK_LOG).strength(0.2f));

    public static final Block INFECTED_OAK_PLANKS_HATCHED = new InfectedOakPlanksHatched(
            BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS).strength(0.2f));

    public static void register() {
        reg("infected_oak_log",          INFECTED_OAK_LOG);
        reg("infected_oak_planks",       INFECTED_OAK_PLANKS);
        reg("infected_oak_log_hatched",  INFECTED_OAK_LOG_HATCHED);
        reg("infected_oak_planks_hatched", INFECTED_OAK_PLANKS_HATCHED);
    }

    private static void reg(String name, Block block) {
        ResourceLocation id = new ResourceLocation(SilenceInTheForest.MOD_ID, name);
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()));
    }
}
