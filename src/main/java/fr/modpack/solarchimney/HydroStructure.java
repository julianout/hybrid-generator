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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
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

    // Cache coordinates, never chunks or block states. The shell includes the base under
    // the whole outlet, so it covers every chunk needed by the water channel too.
    static Plan plan(BlockPos controller, Direction facing, HydroTiers tiers) {
        var chunks = new LinkedHashMap<ChunkPos, ChunkPlan>();
        for (var stage : tiers.stages()) {
            for (var cell : parts(controller, facing, stage)) {
                chunks.computeIfAbsent(new ChunkPos(cell.pos()), ChunkPlan::new).cells().add(cell);
            }
        }
        int stages = tiers.stages().size();
        if (stages > 0) {
            for (int distance = 1; distance <= OUTLET_LENGTH; distance++) {
                var pos = controller.above().relative(facing, distance);
                chunks.get(new ChunkPos(pos)).channel().add(pos);
            }
            var shaft = chunks.get(new ChunkPos(controller)).channel();
            for (int y = 1; y < HydroTiers.head(stages); y++) shaft.add(controller.above(y));
        }
        return new Plan(stages, List.copyOf(chunks.values()));
    }

    static Formation inspect(ServerLevel level, BlockPos controller, Plan plan) {
        int formed = plan.stages();
        int blockedAt = Integer.MAX_VALUE;
        // One non-loading lookup per occupied chunk. Read the actual blocks even for a
        // second FE request in this tick, including datapack runners without our hooks.
        for (var section : plan.chunks()) {
            var chunk = level.getChunkSource().getChunkNow(section.pos().x, section.pos().z);
            if (chunk == null) return new Formation(0, Flow.UNLOADED);
            for (var cell : section.cells()) {
                if (cell.tier() > formed) break;
                if (!chunk.getBlockState(cell.pos()).is(cell.block())) {
                    formed = cell.tier() - 1;
                    break;
                }
            }
            for (var pos : section.channel()) {
                if (pos.getY() >= blockedAt || pos.getY() >= controller.getY() + HydroTiers.head(formed)) break;
                if (!chunk.getBlockState(pos).isAir()) {
                    blockedAt = pos.getY();
                    break;
                }
            }
        }
        if (formed == 0) return new Formation(0, Flow.INCOMPLETE);
        // A later chunk may lower the tier. Its intake is then below the original roof.
        return new Formation(formed, blockedAt < controller.getY() + HydroTiers.head(formed) ? Flow.BLOCKED : Flow.RUNNING);
    }

    static Discharge discharge(Level level, BlockPos controller, Direction facing) {
        var lip = controller.relative(facing, OUTLET_LENGTH + 1);
        if (!level.hasChunkAt(lip) || !level.isEmptyBlock(lip.above())) return Discharge.CONFINED;
        return level.isEmptyBlock(lip) ? Discharge.DROP : Discharge.SHALLOW;
    }

    static Report assembly(ServerLevel level, BlockPos controller, Direction facing, HydroTiers tiers, int target) {
        if (target > tiers.stages().size()) return new Report(Assembly.COMPLETE, List.of(), Map.of());
        IntakeMove move = null;
        int top = HydroTiers.head(target);
        for (int y = 1; y <= top; y++) {
            var pos = controller.above(y);
            boolean previous = target > 1 && y == HydroTiers.head(target - 1);
            if (!openChannel(level, pos, previous || y == top)) {
                return new Report(Assembly.BLOCKED, List.of(), Map.of());
            }
            if (previous && level.getBlockState(pos).is(ModContent.HYDRO_INTAKE.get())) {
                move = new IntakeMove(pos, controller.above(top));
            }
            if (y == top && move != null && !move.canMove(level)) {
                return new Report(Assembly.BLOCKED, List.of(), Map.of());
            }
        }
        for (int distance = 1; distance <= OUTLET_LENGTH; distance++) {
            if (!openChannel(level, controller.above().relative(facing, distance), false)) {
                return new Report(Assembly.BLOCKED, List.of(), Map.of());
            }
        }
        var missing = new ArrayList<Cell>();
        var needed = new LinkedHashMap<Item, Integer>();
        for (int tier = 1; tier <= target; tier++) {
            for (var cell : parts(controller, facing, tiers.get(tier))) {
                if (level.isOutsideBuildHeight(cell.pos()) || !level.hasChunkAt(cell.pos())) {
                    return new Report(Assembly.BLOCKED, List.of(), Map.of());
                }
                var existing = level.getBlockState(cell.pos());
                if (existing.is(cell.block())) continue;
                if (!existing.isAir() || !level.isUnobstructed(cell.block().defaultBlockState(), cell.pos(), CollisionContext.empty())) {
                    return new Report(Assembly.BLOCKED, List.of(), Map.of());
                }
                missing.add(cell);
                needed.merge(cell.block().asItem(), 1, Integer::sum);
            }
        }
        return new Report(Assembly.READY, List.copyOf(missing), java.util.Collections.unmodifiableMap(needed), move);
    }

    private static boolean openChannel(ServerLevel level, BlockPos pos, boolean allowIntake) {
        if (level.isOutsideBuildHeight(pos) || !level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(pos);
        return state.isAir() || allowIntake && state.is(ModContent.HYDRO_INTAKE.get());
    }

    static boolean assemble(ServerLevel level, ServerPlayer player, Report report) {
        if (report.state() != Assembly.READY || report.missing().isEmpty() || player.isSpectator()
            || !player.getAbilities().mayBuild || level.captureBlockSnapshots || level.restoringBlockSnapshots) return false;
        for (var cell : report.missing()) {
            if (!level.mayInteract(player, cell.pos()) || !player.mayUseItemAt(cell.pos(), Direction.UP, cell.block().asItem().getDefaultInstance())) return false;
        }
        if (!hasMaterials(player, report.needed())) return false;
        var move = report.move();
        if (move != null && !move.allowed(level, player)) return false;
        var snapshots = new ArrayList<BlockSnapshot>();
        try {
            boolean placed = StructurePlacement.capture(level, snapshots, () -> {
                for (var cell : report.missing()) {
                    if (!level.getBlockState(cell.pos()).isAir()
                        || !level.setBlock(cell.pos(), cell.block().defaultBlockState(), Block.UPDATE_ALL)) return false;
                }
                return move == null || move.apply(level);
            });
            boolean canceled = placed && (snapshots.size() == 1
                ? EventHooks.onBlockPlace(player, snapshots.getFirst(), Direction.UP)
                : EventHooks.onMultiBlockPlace(player, snapshots, Direction.UP));
            if (!placed || canceled || (move != null && !move.finished(level)) || !hasMaterials(player, report.needed())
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
                    if (across != 0 || depth == 1) cells.add(new Cell(controller.relative(right, across).relative(facing, depth), shell, 1));
                }
            }
            var lip = controller.relative(facing, OUTLET_LENGTH);
            cells.add(new Cell(lip, shell, 1));
            cells.add(new Cell(lip.above().relative(right), shell, 1));
            cells.add(new Cell(lip.above().relative(right.getOpposite()), shell, 1));
        }
        for (int i = 0; i < stage.layers().size(); i++) {
            int y = top - stage.layers().size() + 1 + i;
            String layer = stage.layers().get(i);
            for (int across = -1; across <= 1; across++) {
                for (int depth = -1; depth <= 1; depth++) {
                    char symbol = layer.charAt((depth + 1) * 4 + across + 1);
                    if (symbol == '.') continue;
                    Block block = symbol == 'G' ? glass : symbol == 'R' ? stage.runner() : shell;
                    cells.add(new Cell(controller.above(y).relative(right, across).relative(facing, depth), block, stage.number()));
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
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var entry : chunk.getBlockEntities().entrySet()) {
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
    record Cell(BlockPos pos, Block block, int tier) {}
    record Plan(int stages, List<ChunkPlan> chunks) {}
    record ChunkPlan(ChunkPos pos, List<Cell> cells, List<BlockPos> channel) {
        private ChunkPlan(ChunkPos pos) { this(pos, new ArrayList<>(), new ArrayList<>()); }
    }
    record Formation(int tier, Flow flow) {}
    record Report(Assembly state, List<Cell> missing, Map<Item, Integer> needed, @Nullable IntakeMove move) {
        Report(Assembly state, List<Cell> missing, Map<Item, Integer> needed) {
            this(state, missing, needed, null);
        }
    }

    private record IntakeMove(BlockPos from, BlockPos to) {
        boolean canMove(ServerLevel level) {
            return level.getBlockEntity(from) instanceof HydroIntakeEntity
                && level.isEmptyBlock(to)
                && level.isUnobstructed(ModContent.HYDRO_INTAKE.get().defaultBlockState(), to, CollisionContext.empty());
        }

        boolean allowed(ServerLevel level, ServerPlayer player) {
            var item = ModContent.HYDRO_INTAKE.get().asItem().getDefaultInstance();
            return canMove(level) && level.mayInteract(player, from) && level.mayInteract(player, to)
                && player.mayUseItemAt(from, Direction.UP, item) && player.mayUseItemAt(to, Direction.UP, item)
                && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, from, level.getBlockState(from), player)).isCanceled();
        }

        // Both positions participate in the shell's snapshot rollback. Read the tank
        // at placement time so a fill since the menu refresh cannot be lost.
        boolean apply(ServerLevel level) {
            if (!canMove(level) || !(level.getBlockEntity(from) instanceof HydroIntakeEntity source)) return false;
            var data = source.saveWithoutMetadata(level.registryAccess());
            var state = source.getBlockState();
            int amount = source.amount();
            if (!level.setBlock(from, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)
                || !level.setBlock(to, state, Block.UPDATE_ALL)
                || !(level.getBlockEntity(to) instanceof HydroIntakeEntity target)) return false;
            target.loadWithComponents(data, level.registryAccess());
            target.setChanged();
            return target.amount() == amount;
        }

        boolean finished(ServerLevel level) {
            return level.isEmptyBlock(from) && level.getBlockEntity(to) instanceof HydroIntakeEntity;
        }
    }
}
