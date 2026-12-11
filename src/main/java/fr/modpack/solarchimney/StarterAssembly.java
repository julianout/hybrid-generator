package fr.modpack.solarchimney;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import org.jetbrains.annotations.Nullable;

final class StarterAssembly {
    private StarterAssembly() {}

    static List<Piece> plan(BlockPos origin, Direction front, int height, int mirrorCount, int maximumReach) {
        var pieces = new ArrayList<Piece>();
        var hatch = origin.relative(front);
        pieces.add(new Piece(origin.above(), Part.RECEIVER, Part.RECEIVER.state()));
        for (int y = 0; y <= height; y++) {
            for (int x = -1; x <= 1; x++) {
                for (int z = -1; z <= 1; z++) {
                    if (x != 0 || z != 0) {
                        var pos = origin.offset(x, y, z);
                        var role = pos.equals(hatch) ? Part.HATCH : Part.CASING;
                        var state = role == Part.HATCH ? role.state().setValue(TurbineBlock.FACING, front) : role.state();
                        pieces.add(new Piece(pos, role, state));
                    }
                }
            }
        }

        int remaining = mirrorCount;
        int firstReach = Math.min(4, maximumReach);
        for (int reach = firstReach; reach <= maximumReach && remaining > 0; reach++) {
            for (int lane = 0; lane < 2 * reach - 1 && remaining > 0; lane++) {
                int across = lane % 2 == 0 ? (lane + 1) / 2 : -(lane + 1) / 2;
                for (var side : Direction.Plane.HORIZONTAL) {
                    if (remaining == 0) {
                        break;
                    }
                    var foot = origin.relative(side, reach).relative(side.getClockWise(), across);
                    for (int y = 0; y < MirrorField.ELEVATION; y++) {
                        pieces.add(new Piece(foot.above(y), Part.POST, Part.POST.state()));
                    }
                    var mirror = Part.MIRROR.state().setValue(HeliostatBlock.FACING, side.getOpposite());
                    pieces.add(new Piece(foot.above(MirrorField.ELEVATION), Part.MIRROR, mirror));
                    remaining--;
                }
            }
        }
        return pieces;
    }

    static int plannedMirrorCount(boolean usesMirrors, int collectors, int minimumMirrors) {
        return usesMirrors && collectors >= minimumMirrors ? 0 : minimumMirrors;
    }

    static boolean hasCompletedStructure(SolarStructure.Status status, int minimumMirrors) {
        if (!status.usesMirrors()) {
            var settings = SolarConfig.settings();
            return status.height() >= settings.minHeight() && status.radius() >= settings.minRadius();
        }
        return status.collectors() >= minimumMirrors && (!status.assembly().requested() || status.housingIntact());
    }

    static Report inspect(ServerLevel level, ServerPlayer player, TurbineEntity turbine) {
        var status = turbine.getStatus();
        return inspect(level, player, turbine, !status.usesMirrors() && status.height() > 0 ? Design.CANOPY : Design.MIRRORS);
    }

    static List<Piece> canopy(BlockPos origin, int height, int radius, int upgraded) {
        var pieces = new ArrayList<Piece>();
        // The structure scan already validated the ordered prefix, including datapack tiers.
        for (int section = upgraded + 1; section <= height; section++) {
            pieces.add(new Piece(origin.above(section), Part.SHAFT, Part.SHAFT.state()));
        }
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x != 0 || z != 0) pieces.add(new Piece(origin.offset(x, 1, z), Part.COLLECTOR, Part.COLLECTOR.state()));
            }
        }
        return pieces;
    }

    static Report inspect(ServerLevel level, ServerPlayer player, TurbineEntity turbine, Design design) {
        var settings = SolarConfig.settings();
        var status = turbine.getStatus();
        int height = Math.max(1, status.height());
        int minimumMirrors = 4 * settings.minRadius();
        if (hasCompletedStructure(status, minimumMirrors) && (status.usesMirrors() == (design == Design.MIRRORS))) {
            return Report.COMPLETE;
        }
        int mirrorsToPlan = plannedMirrorCount(status.usesMirrors(), status.collectors(), minimumMirrors);
        var origin = turbine.getBlockPos();
        var front = turbine.getBlockState().getValue(TurbineBlock.FACING);
        var planned = design == Design.CANOPY ? canopy(origin, settings.minHeight(), settings.minRadius(),
            status.usesMirrors() ? 0 : status.tier().number() - 1)
            : plan(origin, front, Math.min(height, settings.maxHeight()), mirrorsToPlan, settings.maxRadius() + 2);
        return inspectPieces(level, player, planned);
    }

    static Report inspectExtension(ServerLevel level, ServerPlayer player, TurbineEntity turbine) {
        var status = turbine.getStatus();
        if (!status.housingIntact() || status.height() >= SolarConfig.settings().maxHeight()) return Report.COMPLETE;
        var layer = new ArrayList<Piece>(8);
        var floor = turbine.getBlockPos().above(status.height() + 1);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                if (x != 0 || z != 0) layer.add(new Piece(floor.offset(x, 0, z), Part.CASING, Part.CASING.state()));
            }
        }
        return inspectPieces(level, player, layer);
    }

    private static Report inspectPieces(ServerLevel level, ServerPlayer player, List<Piece> planned) {
        var pieces = new ArrayList<Piece>();
        var required = new EnumMap<Part, Integer>(Part.class);
        BlockPos blocked = null;
        Result blocker = Result.READY;
        for (var piece : planned) {
            var spot = inspectSpot(level, piece);
            if (spot == Spot.DONE) {
                continue;
            }
            if (spot == Spot.EMPTY && !level.mayInteract(player, piece.pos())) {
                if (blocked == null) {
                    blocked = piece.pos();
                    blocker = Result.PROTECTED;
                }
            } else if (spot != Spot.EMPTY && blocked == null) {
                blocked = piece.pos();
                blocker = spot == Spot.UNLOADED ? Result.UNLOADED : Result.BLOCKED;
            }
            pieces.add(piece);
            required.merge(piece.part(), 1, Integer::sum);
        }
        if (pieces.isEmpty()) {
            return Report.COMPLETE;
        }
        var missing = missingFrom(player.getInventory(), required);
        return new Report(List.copyOf(pieces), Map.copyOf(required), missing,
            blocked == null && !missing.isEmpty() ? Result.MISSING : blocker, blocked);
    }

    static Spot inspectSpot(Level level, Piece piece) {
        var pos = piece.pos();
        if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)) {
            return Spot.BLOCKED;
        }
        if (!level.hasChunkAt(pos)) {
            return Spot.UNLOADED;
        }
        var existing = level.getBlockState(pos);
        if (piece.matches(existing)) {
            return Spot.DONE;
        }
        return existing.isAir() && level.isUnobstructed(piece.state(), pos, CollisionContext.empty())
            ? Spot.EMPTY : Spot.BLOCKED;
    }

    static Result assemble(ServerLevel level, ServerPlayer player, TurbineEntity turbine) {
        var status = turbine.getStatus();
        return assemble(level, player, turbine, !status.usesMirrors() && status.height() > 0 ? Design.CANOPY : Design.MIRRORS);
    }

    static Result assemble(ServerLevel level, ServerPlayer player, TurbineEntity turbine, Design design) {
        return placeReport(level, player, turbine, inspect(level, player, turbine, design));
    }

    static Result assembleExtension(ServerLevel level, ServerPlayer player, TurbineEntity turbine) {
        return placeReport(level, player, turbine, inspectExtension(level, player, turbine));
    }

    private static Result placeReport(ServerLevel level, ServerPlayer player, TurbineEntity turbine, Report report) {
        if (!player.getAbilities().mayBuild || player.isSpectator()) {
            return Result.PROTECTED;
        }
        if (report.result() != Result.READY) {
            return report.result();
        }
        if (level.captureBlockSnapshots || level.restoringBlockSnapshots) {
            return Result.FAILED;
        }

        var snapshots = new ArrayList<BlockSnapshot>();
        try {
            if (!place(level, report.pieces(), snapshots)) {
                StructurePlacement.rollback(level, snapshots);
                return Result.BLOCKED;
            }
            boolean canceled = snapshots.size() == 1
                ? EventHooks.onBlockPlace(player, snapshots.getFirst(), Direction.UP)
                : EventHooks.onMultiBlockPlace(player, snapshots, Direction.UP);
            if (canceled) {
                StructurePlacement.rollback(level, snapshots);
                return Result.PROTECTED;
            }
            if (!missingFrom(player.getInventory(), report.required()).isEmpty()) {
                StructurePlacement.rollback(level, snapshots);
                return Result.MISSING;
            }
            for (var piece : report.pieces()) {
                if (!piece.matches(level.getBlockState(piece.pos()))) {
                    StructurePlacement.rollback(level, snapshots);
                    return Result.BLOCKED;
                }
            }
        } catch (RuntimeException error) {
            StructurePlacement.rollback(level, snapshots);
            LogUtils.getLogger().warn("Could not assemble the solar starter at {}", turbine.getBlockPos(), error);
            return Result.FAILED;
        }

        if (!player.getAbilities().instabuild) removeMaterials(player.getInventory(), report.required());
        StructurePlacement.notifyChanges(level, snapshots);
        turbine.invalidateStructure();
        player.getInventory().setChanged();
        return Result.COMPLETE;
    }

    private static boolean place(ServerLevel level, List<Piece> pieces, List<BlockSnapshot> snapshots) {
        return StructurePlacement.capture(level, snapshots, () -> {
            for (var piece : pieces) {
                if (inspectSpot(level, piece) != Spot.EMPTY || !level.setBlock(piece.pos(), piece.state(), Block.UPDATE_ALL)) {
                    return false;
                }
            }
            return true;
        });
    }

    private static Map<Part, Integer> missingFrom(Inventory inventory, Map<Part, Integer> required) {
        if (inventory.player.getAbilities().instabuild) return Map.of();
        var missing = new EnumMap<Part, Integer>(Part.class);
        required.forEach((part, count) -> {
            int remaining = count;
            for (int i = 0; i < Inventory.INVENTORY_SIZE && remaining > 0; i++) {
                var stack = inventory.getItem(i);
                if (stack.is(part.item())) {
                    remaining -= stack.getCount();
                }
            }
            if (remaining > 0) {
                missing.put(part, remaining);
            }
        });
        return Map.copyOf(missing);
    }

    private static void removeMaterials(Inventory inventory, Map<Part, Integer> required) {
        required.forEach((part, count) -> {
            int remaining = count;
            for (int i = 0; i < Inventory.INVENTORY_SIZE && remaining > 0; i++) {
                var stack = inventory.getItem(i);
                if (stack.is(part.item())) {
                    remaining -= inventory.removeItem(i, Math.min(stack.getCount(), remaining)).getCount();
                }
            }
        });
    }

    enum Design { CANOPY, MIRRORS }

    enum Part {
        RECEIVER(ModContent.RECEIVER), CASING(ModContent.CONCENTRATOR_CASING), HATCH(ModContent.SERVICE_HATCH),
        MIRROR(ModContent.HELIOSTAT), POST(ModContent.GANTRY), SHAFT(ModContent.SHAFT), COLLECTOR(ModContent.COLLECTOR);

        private final Supplier<? extends Block> block;

        Part(Supplier<? extends Block> block) {
            this.block = block;
        }

        Item item() {
            return block.get().asItem();
        }

        BlockState state() {
            return block.get().defaultBlockState();
        }
    }

    enum Result {
        READY, MISSING, BLOCKED, UNLOADED, PROTECTED, COMPLETE, FAILED
    }

    enum Spot {
        DONE, EMPTY, BLOCKED, UNLOADED
    }

    record Piece(BlockPos pos, Part part, BlockState state) {
        private boolean matches(BlockState existing) {
            return switch (part) {
                case RECEIVER -> existing.is(MirrorField.RECEIVERS);
                case CASING -> existing.is(ConcentratorAssembly.CASINGS);
                case HATCH -> existing.is(ModContent.SERVICE_HATCH.get())
                    && existing.getValue(TurbineBlock.FACING) == state.getValue(TurbineBlock.FACING);
                case MIRROR -> existing.is(MirrorField.HELIOSTATS) && (!existing.hasProperty(HeliostatBlock.FACING)
                    || existing.getValue(HeliostatBlock.FACING) == state.getValue(HeliostatBlock.FACING));
                case POST -> existing.is(ModContent.GANTRY.get());
                case SHAFT -> existing.is(SolarStructure.SHAFTS);
                case COLLECTOR -> existing.is(SolarStructure.COLLECTORS);
            };
        }
    }

    record Report(List<Piece> pieces, Map<Part, Integer> required, Map<Part, Integer> missing, Result result,
                  @Nullable BlockPos blocked) {
        private static final Report COMPLETE = new Report(List.of(), Map.of(), Map.of(), Result.COMPLETE, null);
    }
}
