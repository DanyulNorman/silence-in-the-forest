package com.danyulnorman.silenceintheforest;

import com.danyulnorman.silenceintheforest.block.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class SifBlocks {

    // --- Infected variants (carry hatch timer on placement) ---

    public static final RotatedPillarBlock INFECTED_OAK_LOG = new InfectedOakLog(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG)
                    .setId(key("infected_oak_log")));

    public static final Block INFECTED_OAK_PLANKS = new InfectedOakPlanks(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS)
                    .setId(key("infected_oak_planks")));

    public static final StairBlock INFECTED_OAK_STAIRS = new InfectedOakStairs(
            Blocks.OAK_PLANKS.defaultBlockState(),
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_STAIRS)
                    .setId(key("infected_oak_stairs")));

    public static final SlabBlock INFECTED_OAK_SLAB = new InfectedOakSlab(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SLAB)
                    .setId(key("infected_oak_slab")));

    public static final FenceBlock INFECTED_OAK_FENCE = new InfectedOakFence(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_FENCE)
                    .setId(key("infected_oak_fence")));

    public static final FenceGateBlock INFECTED_OAK_FENCE_GATE = new InfectedOakFenceGate(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_FENCE_GATE)
                    .setId(key("infected_oak_fence_gate")));

    // --- Grave marker: placed at death position as a landmark ---

    public static final Block VASHTA_GRAVE = new VashtaGraveBlock(
            BlockBehaviour.Properties.of().setId(key("vashta_grave"))
                    .strength(1.5f).sound(SoundType.BONE_BLOCK));

    // --- Hatched variants (cosmetic only, drop nothing) ---

    public static final RotatedPillarBlock INFECTED_OAK_LOG_HATCHED = new InfectedOakLogHatched(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LOG).strength(0.2f)
                    .setId(key("infected_oak_log_hatched")));

    public static final Block INFECTED_OAK_PLANKS_HATCHED = new InfectedOakPlanksHatched(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(0.2f)
                    .setId(key("infected_oak_planks_hatched")));

    public static final StairBlock INFECTED_OAK_STAIRS_HATCHED = new InfectedOakStairsHatched(
            Blocks.OAK_PLANKS.defaultBlockState(),
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_STAIRS).strength(0.2f)
                    .setId(key("infected_oak_stairs_hatched")));

    public static final SlabBlock INFECTED_OAK_SLAB_HATCHED = new InfectedOakSlabHatched(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_SLAB).strength(0.2f)
                    .setId(key("infected_oak_slab_hatched")));

    public static final FenceBlock INFECTED_OAK_FENCE_HATCHED = new InfectedOakFenceHatched(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_FENCE).strength(0.2f)
                    .setId(key("infected_oak_fence_hatched")));

    public static final FenceGateBlock INFECTED_OAK_FENCE_GATE_HATCHED = new InfectedOakFenceGateHatched(
            BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_FENCE_GATE).strength(0.2f)
                    .setId(key("infected_oak_fence_gate_hatched")));

    // --- Registration ---

    public static void register() {
        reg("vashta_grave",                    VASHTA_GRAVE);
        reg("infected_oak_log",                INFECTED_OAK_LOG);
        reg("infected_oak_planks",             INFECTED_OAK_PLANKS);
        reg("infected_oak_stairs",             INFECTED_OAK_STAIRS);
        reg("infected_oak_slab",               INFECTED_OAK_SLAB);
        reg("infected_oak_fence",              INFECTED_OAK_FENCE);
        reg("infected_oak_fence_gate",         INFECTED_OAK_FENCE_GATE);
        reg("infected_oak_log_hatched",        INFECTED_OAK_LOG_HATCHED);
        reg("infected_oak_planks_hatched",     INFECTED_OAK_PLANKS_HATCHED);
        reg("infected_oak_stairs_hatched",     INFECTED_OAK_STAIRS_HATCHED);
        reg("infected_oak_slab_hatched",       INFECTED_OAK_SLAB_HATCHED);
        reg("infected_oak_fence_hatched",      INFECTED_OAK_FENCE_HATCHED);
        reg("infected_oak_fence_gate_hatched", INFECTED_OAK_FENCE_GATE_HATCHED);
    }

    private static void reg(String name, Block block) {
        Identifier id = Identifier.fromNamespaceAndPath(SilenceInTheForest.MOD_ID, name);
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
        Registry.register(BuiltInRegistries.ITEM, id,
                new BlockItem(block, new Item.Properties().setId(itemKey)));
    }

    private static ResourceKey<Block> key(String name) {
        return ResourceKey.create(Registries.BLOCK,
                Identifier.fromNamespaceAndPath(SilenceInTheForest.MOD_ID, name));
    }

    // --- Hatch helper: maps an infected block state to its hatched equivalent ---

    public static BlockState getHatchedState(BlockState current) {
        if (current.is(INFECTED_OAK_LOG))
            return INFECTED_OAK_LOG_HATCHED.defaultBlockState()
                    .setValue(RotatedPillarBlock.AXIS, current.getValue(RotatedPillarBlock.AXIS));

        if (current.is(INFECTED_OAK_PLANKS))
            return INFECTED_OAK_PLANKS_HATCHED.defaultBlockState();

        if (current.is(INFECTED_OAK_STAIRS))
            return INFECTED_OAK_STAIRS_HATCHED.defaultBlockState()
                    .setValue(StairBlock.FACING,     current.getValue(StairBlock.FACING))
                    .setValue(StairBlock.HALF,       current.getValue(StairBlock.HALF))
                    .setValue(StairBlock.SHAPE,      current.getValue(StairBlock.SHAPE))
                    .setValue(BlockStateProperties.WATERLOGGED, current.getValue(BlockStateProperties.WATERLOGGED));

        if (current.is(INFECTED_OAK_SLAB))
            return INFECTED_OAK_SLAB_HATCHED.defaultBlockState()
                    .setValue(SlabBlock.TYPE,        current.getValue(SlabBlock.TYPE))
                    .setValue(BlockStateProperties.WATERLOGGED, current.getValue(BlockStateProperties.WATERLOGGED));

        if (current.is(INFECTED_OAK_FENCE))
            return INFECTED_OAK_FENCE_HATCHED.defaultBlockState();

        if (current.is(INFECTED_OAK_FENCE_GATE))
            return INFECTED_OAK_FENCE_GATE_HATCHED.defaultBlockState()
                    .setValue(FenceGateBlock.FACING,  current.getValue(FenceGateBlock.FACING))
                    .setValue(FenceGateBlock.OPEN,    current.getValue(FenceGateBlock.OPEN))
                    .setValue(FenceGateBlock.IN_WALL, current.getValue(FenceGateBlock.IN_WALL));

        return null;
    }
}
