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
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        VashtaWorldData.get(level.getServer()).removeHatchedBlock(pos);
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
    }
}
