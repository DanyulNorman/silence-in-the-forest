package com.danyulnorman.silenceintheforest.block;

import com.danyulnorman.silenceintheforest.SifConfig;
import com.danyulnorman.silenceintheforest.VashtaWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.WoodType;

public class InfectedOakFenceGate extends FenceGateBlock {
    public InfectedOakFenceGate(BlockBehaviour.Properties properties) {
        super(properties, WoodType.OAK);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide && level instanceof ServerLevel serverLevel
                && serverLevel.random.nextFloat() < SifConfig.HATCH_CHANCE) {
            long range = SifConfig.HATCH_MAX_TICKS - SifConfig.HATCH_MIN_TICKS;
            long hatchAt = serverLevel.getGameTime()
                    + SifConfig.HATCH_MIN_TICKS
                    + (long)(serverLevel.random.nextFloat() * range);
            VashtaWorldData.get(serverLevel.getServer()).addInfectedBlock(pos, hatchAt);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!level.isClientSide && !state.is(newState.getBlock())
                && level instanceof ServerLevel serverLevel) {
            VashtaWorldData.get(serverLevel.getServer()).removeInfectedBlock(pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
