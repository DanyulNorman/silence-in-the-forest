package com.danyulnorman.silenceintheforest.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

public class VashtaGraveBlock extends Block implements EntityBlock {

    public VashtaGraveBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new VashtaGraveBlockEntity(pos, state);
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && !level.isClientSide) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof VashtaGraveBlockEntity grave) {
                for (ItemStack item : grave.getStoredItems()) {
                    if (!item.isEmpty()) Block.popResource(level, pos, item);
                }
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
