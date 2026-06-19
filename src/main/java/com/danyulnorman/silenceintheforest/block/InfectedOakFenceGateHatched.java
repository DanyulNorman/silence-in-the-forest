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
        super(WoodType.OAK, properties);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        VashtaWorldData.get(level.getServer()).removeHatchedBlock(pos);
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
    }
}
