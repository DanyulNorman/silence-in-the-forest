package com.danyulnorman.silenceintheforest.block;

import com.danyulnorman.silenceintheforest.VashtaWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class InfectedOakPlanksHatched extends Block {
    public InfectedOakPlanksHatched(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide && !state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            VashtaWorldData.get(serverLevel.getServer()).removeHatchedBlock(pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
