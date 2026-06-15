package com.danyulnorman.silenceintheforest.block;

import com.danyulnorman.silenceintheforest.SifConfig;
import com.danyulnorman.silenceintheforest.VashtaWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class InfectedOakLog extends RotatedPillarBlock {
    public InfectedOakLog(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide && level instanceof ServerLevel serverLevel
                && serverLevel.random.nextFloat() < SifConfig.HATCH_CHANCE) {
            VashtaWorldData data = VashtaWorldData.get(serverLevel.getServer());
            long range = SifConfig.HATCH_MAX_TICKS - SifConfig.HATCH_MIN_TICKS;
            long hatchAt = serverLevel.getGameTime()
                    + SifConfig.HATCH_MIN_TICKS
                    + (long)(serverLevel.random.nextFloat() * range);
            data.addInfectedBlock(pos, hatchAt);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        // Only clean up if actually replaced by a different block type, not just rotated
        if (!level.isClientSide && !state.is(newState.getBlock())
                && level instanceof ServerLevel serverLevel) {
            VashtaWorldData.get(serverLevel.getServer()).removeInfectedBlock(pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
