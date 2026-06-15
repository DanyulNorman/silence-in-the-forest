package com.danyulnorman.silenceintheforest;

import com.danyulnorman.silenceintheforest.block.*;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public class SifBlocks {

    // --- Infected variants (carry hatch timer on placement) ---

    public static final RotatedPillarBlock INFECTED_OAK_LOG = new InfectedOakLog(
            BlockBehaviour.Properties.copy(Blocks.OAK_LOG));

    public static final Block INFECTED_OAK_PLANKS = new InfectedOakPlanks(
            BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS));

    public static final StairBlock INFECTED_OAK_STAIRS = new InfectedOakStairs(
            Blocks.OAK_PLANKS.defaultBlockState(),
            BlockBehaviour.Properties.copy(Blocks.OAK_STAIRS));

    public static final SlabBlock INFECTED_OAK_SLAB = new InfectedOakSlab(
            BlockBehaviour.Properties.copy(Blocks.OAK_SLAB));

    public static final FenceBlock INFECTED_OAK_FENCE = new InfectedOakFence(
            BlockBehaviour.Properties.copy(Blocks.OAK_FENCE));

    public static final FenceGateBlock INFECTED_OAK_FENCE_GATE = new InfectedOakFenceGate(
            BlockBehaviour.Properties.copy(Blocks.OAK_FENCE_GATE));

    // --- Grave: spawns at death location, drops all stored items when broken ---

    public static final VashtaGraveBlock VASHTA_GRAVE = new VashtaGraveBlock(
            BlockBehaviour.Properties.of().strength(2.0f).sound(SoundType.STONE));

    public static BlockEntityType<VashtaGraveBlockEntity> VASHTA_GRAVE_ENTITY;

    // --- Hatched variants (cosmetic only, drop nothing) ---

    public static final RotatedPillarBlock INFECTED_OAK_LOG_HATCHED = new InfectedOakLogHatched(
            BlockBehaviour.Properties.copy(Blocks.OAK_LOG).strength(0.2f));

    public static final Block INFECTED_OAK_PLANKS_HATCHED = new InfectedOakPlanksHatched(
            BlockBehaviour.Properties.copy(Blocks.OAK_PLANKS).strength(0.2f));

    public static final StairBlock INFECTED_OAK_STAIRS_HATCHED = new InfectedOakStairsHatched(
            Blocks.OAK_PLANKS.defaultBlockState(),
            BlockBehaviour.Properties.copy(Blocks.OAK_STAIRS).strength(0.2f));

    public static final SlabBlock INFECTED_OAK_SLAB_HATCHED = new InfectedOakSlabHatched(
            BlockBehaviour.Properties.copy(Blocks.OAK_SLAB).strength(0.2f));

    public static final FenceBlock INFECTED_OAK_FENCE_HATCHED = new InfectedOakFenceHatched(
            BlockBehaviour.Properties.copy(Blocks.OAK_FENCE).strength(0.2f));

    public static final FenceGateBlock INFECTED_OAK_FENCE_GATE_HATCHED = new InfectedOakFenceGateHatched(
            BlockBehaviour.Properties.copy(Blocks.OAK_FENCE_GATE).strength(0.2f));

    // --- Registration ---

    public static void register() {
        reg("vashta_grave", VASHTA_GRAVE);
        VASHTA_GRAVE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
                new ResourceLocation(SilenceInTheForest.MOD_ID, "vashta_grave"),
                BlockEntityType.Builder.of(VashtaGraveBlockEntity::new, VASHTA_GRAVE).build(null));

        reg("infected_oak_log",               INFECTED_OAK_LOG);
        reg("infected_oak_planks",            INFECTED_OAK_PLANKS);
        reg("infected_oak_stairs",            INFECTED_OAK_STAIRS);
        reg("infected_oak_slab",              INFECTED_OAK_SLAB);
        reg("infected_oak_fence",             INFECTED_OAK_FENCE);
        reg("infected_oak_fence_gate",        INFECTED_OAK_FENCE_GATE);
        reg("infected_oak_log_hatched",       INFECTED_OAK_LOG_HATCHED);
        reg("infected_oak_planks_hatched",    INFECTED_OAK_PLANKS_HATCHED);
        reg("infected_oak_stairs_hatched",    INFECTED_OAK_STAIRS_HATCHED);
        reg("infected_oak_slab_hatched",      INFECTED_OAK_SLAB_HATCHED);
        reg("infected_oak_fence_hatched",     INFECTED_OAK_FENCE_HATCHED);
        reg("infected_oak_fence_gate_hatched", INFECTED_OAK_FENCE_GATE_HATCHED);
    }

    private static void reg(String name, Block block) {
        ResourceLocation id = new ResourceLocation(SilenceInTheForest.MOD_ID, name);
        Registry.register(BuiltInRegistries.BLOCK, id, block);
        Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties()));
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
