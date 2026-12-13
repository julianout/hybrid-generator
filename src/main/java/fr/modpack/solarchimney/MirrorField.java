package fr.modpack.solarchimney;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

final class MirrorField {
    static final int ELEVATION = 3;
    static final int MIN_REACH = 3;
    static final TagKey<Block> RECEIVERS = TagKey.create(Registries.BLOCK, SolarChimney.id("receivers"));
    static final TagKey<Block> HELIOSTATS = TagKey.create(Registries.BLOCK, SolarChimney.id("heliostats"));

    private MirrorField() {}

    static Sample scan(ServerLevel level, BlockPos turbine, int extent, boolean housed, @Nullable Sample previous) {
        var clear = previous == null ? null : previous.clearPaths();
        if (clear != null && (clear.housed() != housed || !SolarStructure.isLoaded(level, turbine, clear.reach())
            || !clear.stillClear(level))) clear = null;
        var sample = new FieldScan(level, turbine, housed, clear, MIN_REACH + extent - 1);
        boolean unloaded = false;
        int reach = 0;
        for (int ring = MIN_REACH; ring < MIN_REACH + extent; ring++) {
            if (!SolarStructure.isLoaded(level, turbine, ring)) {
                unloaded = true;
                break;
            }
            int beforeRing = sample.mirrors;
            // The four diagonals are kept open as access paths.
            for (int across = 1 - ring; across < ring; across++) {
                sample.check(-ring, across, Direction.WEST);
                sample.check(ring, across, Direction.EAST);
                sample.check(across, -ring, Direction.NORTH);
                sample.check(across, ring, Direction.SOUTH);
            }
            if (sample.mirrors > beforeRing) {
                reach = ring;
            }
        }
        sample.invalidatePreviousOwners(previous);
        return new Sample(reach, sample.mirrors, sample.lit, unloaded, List.copyOf(sample.rays.values()),
            sample.paths(housed, reach), sample.assigned);
    }

    static Vec3 mirrorFocus(BlockPos mirror) {
        return Vec3.atBottomCenterOf(mirror).add(0, 0.58, 0);
    }

    static boolean isAimedMirror(BlockState state, Direction side) {
        return state.is(HELIOSTATS) && (!state.hasProperty(HeliostatBlock.FACING)
            || state.getValue(HeliostatBlock.FACING) == side.getOpposite());
    }

    @Nullable
    static TurbineEntity targetOf(ServerLevel level, BlockPos mirror, BlockState state) {
        int reach = SolarConfig.settings().maxRadius() + MIN_REACH - 1;
        return Receivers.around(level, mirror.below(ELEVATION), reach, reach).nearest(mirror, state);
    }

    record PlanCheck(@Nullable BlockPos blocked, int clear) {}

    static PlanCheck checkPlan(ServerLevel level, TurbineEntity turbine, List<StarterAssembly.Piece> plan, int reach) {
        var origin = turbine.getBlockPos();
        int maxReach = SolarConfig.settings().maxRadius() + MIN_REACH - 1;
        var receivers = Receivers.around(level, origin, maxReach + reach, maxReach);
        // The starter includes a receiver which may not have been placed yet.
        if (!level.getBlockState(origin.above()).is(RECEIVERS)) {
            receivers.candidates().add(new Receiver(turbine, reach));
        }
        var scan = new FieldScan(level, origin, true, null, maxReach);
        BlockPos firstObstacle = null;
        int clear = 0;
        for (var piece : plan) {
            if (piece.part() != StarterAssembly.Part.MIRROR) continue;
            var pos = piece.pos();
            var state = level.getBlockState(pos);
            if (!state.is(HELIOSTATS)) state = piece.state();
            var side = piece.state().getValue(HeliostatBlock.FACING).getOpposite();
            if (receivers.nearest(pos, state) != turbine || !scan.clearPath(pos, side)
                || level.dimensionType().hasSkyLight() && !SolarStructure.isExposed(level, pos.getX(), pos.getY() + 1, pos.getZ())) {
                if (firstObstacle == null) firstObstacle = pos;
            } else {
                clear++;
            }
        }
        return new PlanCheck(firstObstacle, clear);
    }

    private record Receiver(TurbineEntity turbine, int reach) {
        boolean accepts(BlockPos mirror, BlockState state) {
            var origin = turbine.getBlockPos();
            int x = mirror.getX() - origin.getX();
            int z = mirror.getZ() - origin.getZ();
            int ring = Math.max(Math.abs(x), Math.abs(z));
            if (ring < MIN_REACH || ring > reach || Math.abs(x) == Math.abs(z)) return false;
            Direction side = Math.abs(x) > Math.abs(z) ? (x > 0 ? Direction.EAST : Direction.WEST)
                : (z > 0 ? Direction.SOUTH : Direction.NORTH);
            return isAimedMirror(state, side);
        }
    }

    // A snapshot lasts one scan. Do not retain block entities across chunk unloads or cache
    // ownership with clear paths: a new receiver can steal a mirror without crossing its ray.
    private record Receivers(List<Receiver> candidates) {
        static Receivers around(ServerLevel level, BlockPos center, int radius, int maxReach) {
            var candidates = new ArrayList<Receiver>();
            for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
                for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                    var chunk = level.getChunkSource().getChunkNow(x, z);
                    if (chunk == null) continue;
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (!(entity instanceof TurbineEntity turbine) || turbine.isRemoved()) continue;
                        var pos = turbine.getBlockPos();
                        if (pos.getY() != center.getY() || Math.abs(pos.getX() - center.getX()) > radius
                            || Math.abs(pos.getZ() - center.getZ()) > radius
                            || !chunk.getBlockState(pos.above()).is(RECEIVERS)) continue;
                        // Field scans stop at the first incomplete ring.
                        int reach = maxReach;
                        while (reach >= MIN_REACH && !SolarStructure.isLoaded(level, pos, reach)) reach--;
                        if (reach >= MIN_REACH) candidates.add(new Receiver(turbine, reach));
                    }
                }
            }
            return new Receivers(candidates);
        }

        @Nullable
        TurbineEntity nearest(BlockPos mirror, BlockState state) {
            TurbineEntity nearest = null;
            double best = Double.POSITIVE_INFINITY;
            for (var candidate : candidates) {
                var pos = candidate.turbine().getBlockPos();
                double distance = pos.distSqr(mirror);
                if (distance > best || !candidate.accepts(mirror, state)) continue;
                if (nearest != null && distance == best) {
                    var other = nearest.getBlockPos();
                    if (pos.getX() > other.getX() || pos.getX() == other.getX() && pos.getZ() >= other.getZ()) continue;
                }
                nearest = candidate.turbine();
                best = distance;
            }
            return nearest;
        }
    }

    static Vec3 receiverFocus(BlockPos turbine, Direction side, boolean housed) {
        double depth = housed ? 1.534 : 0.495;
        return Vec3.atBottomCenterOf(turbine).add(side.getStepX() * depth, 1.50, side.getStepZ() * depth);
    }

    // Only reuse paths through air and mirrors. Recheck their union once per scan.
    // Other blocks may have dynamic collision shapes, so trace those fields normally.
    private record ClearPaths(boolean housed, int reach, LongOpenHashSet mirrors, long[] cells) {
        boolean stillClear(ServerLevel level) {
            var pos = new BlockPos.MutableBlockPos();
            for (long cell : cells) {
                var state = level.getBlockState(pos.set(cell));
                if (!state.is(Blocks.AIR) && !state.is(HELIOSTATS)) return false;
            }
            return true;
        }
    }

    private static final class FieldScan {
        @Nullable private final ClearPaths previous;
        private final LongOpenHashSet clearMirrors = new LongOpenHashSet();
        private boolean cacheable = true;

        @Nullable private ClearPaths paths(boolean housed, int reach) {
            if (!cacheable || lit == 0) return null;
            if (previous != null) {
                // A new lit mirror needs a fresh union on the following scan.
                return pathShapes.isEmpty() ? previous : null;
            }
            return new ClearPaths(housed, reach, clearMirrors, pathShapes.keySet().toLongArray());
        }

        private final ServerLevel level;
        private final BlockPos turbine;
        private final int maxReach;
        private final LongOpenHashSet assigned = new LongOpenHashSet();
        @Nullable private Receivers receivers;
        private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        private final EnumMap<Direction, Target> targets = new EnumMap<>(Direction.class);
        private final EnumMap<Direction, BlockPos> rays = new EnumMap<>(Direction.class);
        // Shared by the rays of this scan only. World edits are picked up by the next scan.
        private final Long2ObjectOpenHashMap<VoxelShape> pathShapes = new Long2ObjectOpenHashMap<>();
        private int mirrors;
        private int lit;

        private FieldScan(ServerLevel level, BlockPos turbine, boolean housed, @Nullable ClearPaths previous, int maxReach) {
            this.previous = previous;
            this.level = level;
            this.turbine = turbine;
            this.maxReach = maxReach;
            var receiver = turbine.above();
            for (var side : Direction.Plane.HORIZONTAL) {
                var focus = receiverFocus(turbine, side, housed);
                // A housed focus lies just outside the lens. The block in front can obstruct the ray.
                targets.put(side, new Target(focus, housed ? receiver.relative(side) : receiver));
            }
        }

        private void invalidatePreviousOwners(@Nullable Sample last) {
            // Neighbouring turbines rescan on different ticks. A newly acquired mirror must
            // not keep supplying the previous controller until its next periodic rescan.
            if (receivers == null || receivers.candidates().size() < 2 || assigned.isEmpty()
                || last != null && last.assigned().containsAll(assigned)) return;
            for (var candidate : receivers.candidates()) {
                if (!candidate.turbine().getBlockPos().equals(turbine)) candidate.turbine().invalidateStructure();
            }
        }

        private void check(int dx, int dz, Direction side) {
            var pos = probe.setWithOffset(turbine, dx, ELEVATION, dz);
            if (level.isOutsideBuildHeight(pos)) {
                return;
            }
            var state = level.getBlockState(pos);
            if (!isAimedMirror(state, side)) {
                return;
            }
            if (receivers == null) receivers = Receivers.around(level, turbine, 2 * maxReach, maxReach);
            var target = receivers.nearest(pos, state);
            if (target == null || !target.getBlockPos().equals(turbine)) return;
            assigned.add(pos.asLong());
            mirrors++;
            if (!level.dimensionType().hasSkyLight() || !SolarStructure.isExposed(level, pos.getX(), pos.getY() + 1, pos.getZ())) {
                return;
            }
            if (!clearPath(pos, side)) return;
            lit++;
            var selected = rays.get(side);
            if (selected == null || crossOffset(pos, side) < crossOffset(selected, side)) {
                rays.put(side, pos.immutable());
            }
        }

        private boolean clearPath(BlockPos pos, Direction side) {
            if (previous != null && previous.mirrors().contains(pos.asLong())) return true;
            var ray = new Ray(mirrorFocus(pos), targets.get(side));
            if (BlockGetter.traverseBlocks(ray.source(), ray.target().focus(), ray, this::hitsObstacle, unused -> false)) {
                return false;
            }
            clearMirrors.add(pos.asLong());
            return true;
        }

        // Reflection ignores fluids and the face of the hit. Stop when we reach the receiver cell.
        private Boolean hitsObstacle(Ray ray, BlockPos pos) {
            if (pos.equals(ray.target().cell())) {
                return false;
            }
            long key = pos.asLong();
            var shape = pathShapes.get(key);
            if (shape == null) {
                var state = level.getBlockState(pos);
                // Adjacent mirrors in the same bank use the same reflected aperture.
                if (state.is(HELIOSTATS)) {
                    shape = Shapes.empty();
                } else {
                    shape = state.getCollisionShape(level, pos, CollisionContext.empty());
                    if (!state.is(Blocks.AIR) || !shape.isEmpty()) cacheable = false;
                }
                pathShapes.put(key, shape);
            }
            return !shape.isEmpty() && shape.clip(ray.source(), ray.target().focus(), pos) != null ? Boolean.TRUE : null;
        }

        private int crossOffset(BlockPos pos, Direction side) {
            return Math.abs(side.getAxis() == Direction.Axis.X ? pos.getZ() - turbine.getZ() : pos.getX() - turbine.getX());
        }
    }

    private record Target(Vec3 focus, BlockPos cell) {}

    private record Ray(Vec3 source, Target target) {}

    record Sample(int reach, int mirrors, int lit, boolean unloaded, List<BlockPos> rays,
                  @Nullable ClearPaths clearPaths, LongOpenHashSet assigned) {}
}
