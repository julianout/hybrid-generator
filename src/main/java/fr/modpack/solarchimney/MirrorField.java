package fr.modpack.solarchimney;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

final class MirrorField {
    static final int ELEVATION = 3;
    static final int MIN_REACH = 3;
    static final TagKey<Block> RECEIVERS = TagKey.create(Registries.BLOCK, SolarChimney.id("receivers"));
    static final TagKey<Block> HELIOSTATS = TagKey.create(Registries.BLOCK, SolarChimney.id("heliostats"));

    private MirrorField() {}

    static Sample scan(ServerLevel level, BlockPos turbine, int extent, boolean housed) {
        var sample = new FieldScan(level, turbine, housed);
        boolean unloaded = false;
        int reach = 0;
        for (int ring = MIN_REACH; ring < MIN_REACH + extent; ring++) {
            if (!SolarStructure.isLoaded(level, turbine, ring)) {
                unloaded = true;
                break;
            }
            int previous = sample.mirrors;
            // The four diagonals are kept open as access paths.
            for (int across = 1 - ring; across < ring; across++) {
                sample.check(-ring, across, Direction.WEST);
                sample.check(ring, across, Direction.EAST);
                sample.check(across, -ring, Direction.NORTH);
                sample.check(across, ring, Direction.SOUTH);
            }
            if (sample.mirrors > previous) {
                reach = ring;
            }
        }
        return new Sample(reach, sample.mirrors, sample.lit, unloaded, List.copyOf(sample.rays.values()));
    }

    static Vec3 mirrorFocus(BlockPos mirror) {
        return Vec3.atBottomCenterOf(mirror).add(0, 0.58, 0);
    }

    static Vec3 receiverFocus(BlockPos turbine, Direction side, boolean housed) {
        double depth = housed ? 1.534 : 0.495;
        return Vec3.atBottomCenterOf(turbine).add(side.getStepX() * depth, 1.50, side.getStepZ() * depth);
    }

    private static final class FieldScan {
        private final ServerLevel level;
        private final BlockPos turbine;
        private final BlockPos receiver;
        private final boolean housed;
        private final EnumMap<Direction, BlockPos> rays = new EnumMap<>(Direction.class);
        private int mirrors;
        private int lit;

        private FieldScan(ServerLevel level, BlockPos turbine, boolean housed) {
            this.level = level;
            this.turbine = turbine;
            receiver = turbine.above();
            this.housed = housed;
        }

        private void check(int dx, int dz, Direction side) {
            var pos = turbine.offset(dx, ELEVATION, dz);
            if (level.isOutsideBuildHeight(pos)) {
                return;
            }
            var state = level.getBlockState(pos);
            if (!state.is(HELIOSTATS) || state.hasProperty(HeliostatBlock.FACING)
                && state.getValue(HeliostatBlock.FACING) != side.getOpposite()) {
                return;
            }
            mirrors++;
            if (!level.dimensionType().hasSkyLight() || !SolarStructure.isExposed(level, pos.getX(), pos.getY() + 1, pos.getZ())) {
                return;
            }
            var hit = level.clip(new ReflectionPath(mirrorFocus(pos), receiverFocus(turbine, side, housed)));
            if (hit.getType() != HitResult.Type.MISS && !hit.getBlockPos().equals(housed ? receiver.relative(side) : receiver)) {
                return;
            }
            lit++;
            var previous = rays.get(side);
            if (previous == null || crossOffset(pos, side) < crossOffset(previous, side)) {
                rays.put(side, pos);
            }
        }

        private int crossOffset(BlockPos pos, Direction side) {
            return Math.abs(side.getAxis() == Direction.Axis.X ? pos.getZ() - turbine.getZ() : pos.getX() - turbine.getX());
        }
    }

    private static final class ReflectionPath extends ClipContext {
        private ReflectionPath(Vec3 source, Vec3 target) {
            super(source, target, Block.COLLIDER, Fluid.NONE, CollisionContext.empty());
        }

        @Override
        public VoxelShape getBlockShape(BlockState state, BlockGetter level, BlockPos pos) {
            // Adjacent mirrors in the same bank use the same reflected aperture.
            return state.is(HELIOSTATS) ? Shapes.empty() : super.getBlockShape(state, level, pos);
        }
    }

    record Sample(int reach, int mirrors, int lit, boolean unloaded, List<BlockPos> rays) {}
}
