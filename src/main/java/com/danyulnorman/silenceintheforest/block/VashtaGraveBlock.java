package com.danyulnorman.silenceintheforest.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public class VashtaGraveBlock extends Block {

    public VashtaGraveBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        // Soul particles drift upward — visible from ~16 blocks, subtle enough
        // not to be distracting once the player has found and cleared the grave.
        if (random.nextInt(4) == 0) {
            double x = pos.getX() + random.nextDouble();
            double y = pos.getY() + 1.1;
            double z = pos.getZ() + random.nextDouble();
            level.addParticle(ParticleTypes.SOUL, x, y, z,
                    0.0, random.nextDouble() * 0.04 + 0.02, 0.0);
        }
    }
}
