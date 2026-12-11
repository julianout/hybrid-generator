package fr.modpack.solarchimney;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import org.jetbrains.annotations.Nullable;

final class HydroStructure {
    static final int OUTLET_LENGTH = 2;

    private HydroStructure() {}

    static HydroTiers tiers(ServerLevel level) {
        return SolarData.forResources(level.getServer().getResourceManager()).hydroTiers();
    }

    static int formedTier(ServerLevel level, BlockPos controller, List<List<Cell>> plan) {
        if (!loaded(level, controller)) return 0;
        int formed = 0;
        for (var layer : plan) {
            for (var cell : layer) {
                if (level.isOutsideBuildHeight(cell.pos()) || !level.getBlockState(cell.pos()).is(cell.block())) return formed;
            }
            formed++;
        }
        return formed;
    }

    private static boolean loaded(ServerLevel level, BlockPos controller) {
        int maxX = (controller.getX() + OUTLET_LENGTH) >> 4;
        int maxZ = (controller.getZ() + OUTLET_LENGTH) >> 4;
        for (int x = (controller.getX() - OUTLET_LENGTH) >> 4; x <= maxX; x++) {
            for (int z = (controller.getZ() - OUTLET_LENGTH) >> 4; z <= maxZ; z++) {
                if (!level.hasChunk(x, z)) return false;
            }
        }
        return true;
    }

    static Flow flow(ServerLevel level, BlockPos controller, Direction facing, HydroTiers.Stage stage) {
        if (!loaded(level, controller)) return Flow.UNLOADED;
        int head = HydroTiers.head(stage.number());
        if (!level.getBlockState(controller.above(head)).is(ModContent.HYDRO_INTAKE.get())) return Flow.NO_SOURCE;
        for (int y = head - 1; y > 0; y--) {
            if (!level.isEmptyBlock(controller.above(y))) return Flow.BLOCKED;
        }
        for (int distance = 1; distance <= OUTLET_LENGTH; distance++) {
            if (!level.isEmptyBlock(controller.above().relative(facing, distance))) return Flow.BLOCKED;
        }
        return Flow.RUNNING;
    }

    static Discharge discharge(Level level, BlockPos controller, Direction facing) {
        var lip = controller.relative(facing, OUTLET_LENGTH + 1);
        if (!level.hasChunkAt(lip) || !level.isEmptyBlock(lip.above())) return Discharge.CONFINED;
        return level.isEmptyBlock(lip) ? Discharge.DROP : Discharge.SHALLOW;
    }

    static Report assembly(ServerLevel level, BlockPos controller, Direction facing, HydroTiers tiers, int target) {
        if (target > tiers.stages().size()) return new Report(Assembly.COMPLETE, List.of(), Map.of());
        if (!loaded(level, controller)) return new Report(Assembly.BLOCKED, List.of(), Map.of());
        for (int y = 1; y <= HydroTiers.head(target); y++) {
            var pos = controller.above(y);
            if (!openChannel(level, pos) && !level.getBlockState(pos).is(ModContent.HYDRO_INTAKE.get())) {
                return new Report(Assembly.BLOCKED, List.of(), Map.of());
            }
        }
        for (int distance = 1; distance <= OUTLET_LENGTH; distance++) {
            if (!openChannel(level, controller.above().relative(facing, distance))) {
                return new Report(Assembly.BLOCKED, List.of(), Map.of());
            }
        }
        var missing = new ArrayList<Cell>();
        var needed = new LinkedHashMap<Item, Integer>();
        for (int tier = 1; tier <= target; tier++) {
            for (var cell : parts(controller, facing, tiers.get(tier))) {
                if (level.isOutsideBuildHeight(cell.pos())) return new Report(Assembly.BLOCKED, List.of(), Map.of());
                var existing = level.getBlockState(cell.pos());
                if (existing.is(cell.block())) continue;
                if (!existing.isAir() || !level.isUnobstructed(cell.block().defaultBlockState(), cell.pos(), CollisionContext.empty())) {
                    return new Report(Assembly.BLOCKED, List.of(), Map.of());
                }
                missing.add(cell);
                needed.merge(cell.block().asItem(), 1, Integer::sum);
            }
        }
        return new Report(Assembly.READY, List.copyOf(missing), java.util.Collections.unmodifiableMap(needed));
    }

    private static boolean openChannel(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return false;
        var state = level.getBlockState(pos);
        return state.isAir() || state.getBlock() instanceof LiquidBlock && state.getFluidState().is(FluidTags.WATER);
    }

    static boolean assemble(ServerLevel level, ServerPlayer player, Report report) {
        if (report.state() != Assembly.READY || report.missing().isEmpty() || player.isSpectator()
            || !player.getAbilities().mayBuild || level.captureBlockSnapshots || level.restoringBlockSnapshots) return false;
        for (var cell : report.missing()) {
            if (!level.mayInteract(player, cell.pos()) || !player.mayUseItemAt(cell.pos(), Direction.UP, cell.block().asItem().getDefaultInstance())) return false;
        }
        if (!hasMaterials(player, report.needed())) return false;
        var snapshots = new ArrayList<BlockSnapshot>();
        try {
            boolean placed = StructurePlacement.capture(level, snapshots, () -> {
                for (var cell : report.missing()) {
                    if (!level.getBlockState(cell.pos()).isAir()
                        || !level.setBlock(cell.pos(), cell.block().defaultBlockState(), Block.UPDATE_ALL)) return false;
                }
                return true;
            });
            boolean canceled = placed && (snapshots.size() == 1
                ? EventHooks.onBlockPlace(player, snapshots.getFirst(), Direction.UP)
                : EventHooks.onMultiBlockPlace(player, snapshots, Direction.UP));
            if (!placed || canceled || !hasMaterials(player, report.needed())
                || report.missing().stream().anyMatch(cell -> !level.getBlockState(cell.pos()).is(cell.block()))) {
                StructurePlacement.rollback(level, snapshots);
                return false;
            }
        } catch (RuntimeException error) {
            StructurePlacement.rollback(level, snapshots);
            LogUtils.getLogger().warn("Could not assemble the water turbine", error);
            return false;
        }
        if (!player.getAbilities().instabuild) {
            report.needed().forEach((item, amount) -> consume(player, item, amount));
            player.getInventory().setChanged();
        }
        StructurePlacement.notifyChanges(level, snapshots);
        return true;
    }

    private static boolean hasMaterials(Player player, Map<Item, Integer> needed) {
        return player.getAbilities().instabuild || needed.entrySet().stream()
            .noneMatch(entry -> count(player, entry.getKey()) < entry.getValue());
    }

    static int count(Player player, Item item) {
        int count = 0;
        for (var stack : player.getInventory().items) if (stack.is(item)) count += stack.getCount();
        return count;
    }

    private static void consume(Player player, Item item, int amount) {
        for (var stack : player.getInventory().items) {
            if (stack.is(item)) {
                int taken = Math.min(amount, stack.getCount());
                stack.shrink(taken);
                amount -= taken;
                if (amount == 0) return;
            }
        }
    }

    static List<Cell> parts(BlockPos controller, Direction facing, HydroTiers.Stage stage) {
        var cells = new ArrayList<Cell>();
        var shell = ModContent.HYDRO_CASING.get();
        var glass = ModContent.HYDRO_WINDOW.get();
        var right = facing.getClockWise();
        int top = HydroTiers.head(stage.number());
        if (stage.number() == 1) {
            // A solid plinth supports the shell. Leave its rear centre open for the FE port.
            for (int across = -1; across <= 1; across++) {
                for (int depth = -1; depth <= 1; depth++) {
                    if (across != 0 || depth == 1) cells.add(new Cell(controller.relative(right, across).relative(facing, depth), shell));
                }
            }
            var lip = controller.relative(facing, OUTLET_LENGTH);
            cells.add(new Cell(lip, shell));
            cells.add(new Cell(lip.above().relative(right), shell));
            cells.add(new Cell(lip.above().relative(right.getOpposite()), shell));
        }
        for (int y = stage.number() == 1 ? 1 : top - 1; y <= top; y++) {
            for (int across = -1; across <= 1; across++) {
                for (int depth = -1; depth <= 1; depth++) {
                    if (across == 0 && (depth == 0 || depth == 1 && y == 1)) continue;
                    Block block = across != 0 || depth == 0 ? shell : depth == 1 ? glass : y == top ? stage.runner() : shell;
                    cells.add(new Cell(controller.above(y).relative(right, across).relative(facing, depth), block));
                }
            }
        }
        return cells;
    }

    static @Nullable HydroTurbineEntity controllerFor(Level level, BlockPos part) {
        HydroTurbineEntity nearest = null;
        double closest = Double.MAX_VALUE;
        int maxX = (part.getX() + OUTLET_LENGTH) >> 4;
        int maxZ = (part.getZ() + OUTLET_LENGTH) >> 4;
        for (int x = (part.getX() - OUTLET_LENGTH) >> 4; x <= maxX; x++) {
            for (int z = (part.getZ() - OUTLET_LENGTH) >> 4; z <= maxZ; z++) {
                if (!level.hasChunk(x, z)) continue;
                for (var entry : level.getChunk(x, z).getBlockEntities().entrySet()) {
                    if (!(entry.getValue() instanceof HydroTurbineEntity turbine)) continue;
                    var pos = entry.getKey();
                    int height = part.getY() - pos.getY();
                    if (height < 0 || height > HydroTiers.head(HydroTiers.LIMIT)
                        || Math.abs(part.getX() - pos.getX()) > OUTLET_LENGTH || Math.abs(part.getZ() - pos.getZ()) > OUTLET_LENGTH) continue;
                    double distance = part.distSqr(pos);
                    if (distance < closest && turbine.usesPart(part)) {
                        closest = distance;
                        nearest = turbine;
                    }
                }
            }
        }
        return nearest;
    }

    enum Flow { INCOMPLETE, NO_SOURCE, NO_WATER, BLOCKED, REDSTONE, UNLOADED, RUNNING }
    enum Discharge { CONFINED, SHALLOW, DROP }
    enum Assembly { READY, BLOCKED, COMPLETE }
    record Cell(BlockPos pos, Block block) {}
    record Report(Assembly state, List<Cell> missing, Map<Item, Integer> needed) {}
}
