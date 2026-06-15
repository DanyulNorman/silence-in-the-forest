package com.danyulnorman.silenceintheforest.block;

import com.danyulnorman.silenceintheforest.VashtaWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WoodType;

public class InfectedOakFenceGateHatched extends FenceGateBlock {
    public InfectedOakFenceGateHatched(BlockBehaviour.Properties properties) {
        super(properties, WoodType.OAK);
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
