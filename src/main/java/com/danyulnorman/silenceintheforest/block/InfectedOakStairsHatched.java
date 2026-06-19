package com.danyulnorman.silenceintheforest.block;

import com.danyulnorman.silenceintheforest.VashtaWorldData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

public class InfectedOakStairsHatched extends StairBlock {
    public InfectedOakStairsHatched(BlockState baseState, BlockBehaviour.Properties properties) {
        super(baseState, properties);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        VashtaWorldData.get(level.getServer()).removeHatchedBlock(pos);
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
    }
}
