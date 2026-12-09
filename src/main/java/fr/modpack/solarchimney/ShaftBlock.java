package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

final class ShaftBlock extends Block {
    ShaftBlock(Properties properties) {
        super(properties);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(6) != 0) {
            return;
        }
        BlockPos.MutableBlockPos below = pos.mutable().move(0, -1, 0);
        for (int distance = 1; distance <= SolarConfig.SHAFT_LIMIT && below.getY() >= level.getMinBuildHeight(); distance++) {
            BlockState block = level.getBlockState(below);
            if (block.is(ModContent.TURBINE.get()) && block.getValue(TurbineBlock.ACTIVE)) {
                level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.35 + random.nextDouble() * 0.3,
                    pos.getY() + random.nextDouble(), pos.getZ() + 0.35 + random.nextDouble() * 0.3, 0, 0.035, 0);
                return;
            }
            if (!block.is(SolarStructure.SHAFTS)) {
                return;
            }
            below.move(0, -1, 0);
        }
    }
}
