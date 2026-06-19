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
        super(WoodType.OAK, properties);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel
                && serverLevel.getRandom().nextFloat() < SifConfig.HATCH_CHANCE) {
            long range = SifConfig.HATCH_MAX_TICKS - SifConfig.HATCH_MIN_TICKS;
            long hatchAt = serverLevel.getGameTime()
                    + SifConfig.HATCH_MIN_TICKS
                    + (long)(serverLevel.getRandom().nextFloat() * range);
            VashtaWorldData.get(serverLevel.getServer()).addInfectedBlock(pos, hatchAt);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        VashtaWorldData.get(level.getServer()).removeInfectedBlock(pos);
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
    }
}
