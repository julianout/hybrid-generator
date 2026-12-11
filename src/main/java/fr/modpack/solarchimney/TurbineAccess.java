package fr.modpack.solarchimney;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = SolarChimney.ID)
final class TurbineAccess {
    private TurbineAccess() {}

    static boolean canOperate(TurbineEntity turbine, Player player) {
        UUID owner = turbine.owner();
        return !SolarConfig.settings().teamAccessOnly() || owner == null || owner.equals(player.getUUID())
            || ModList.get().isLoaded("ftbteams") && FtbTeamsAccess.areTeammates(owner, player.getUUID());
    }

    static void showAccessDenied(Player player) {
        player.displayClientMessage(Component.translatable("screen.solar_chimney.team_access_denied"), true);
    }

    @SubscribeEvent
    static void usePart(UseItemOnBlockEvent event) {
        if (event.getUsePhase() != UseItemOnBlockEvent.UsePhase.BLOCK
            || event.getHand() != InteractionHand.MAIN_HAND
            || !(event.getPlayer() instanceof ServerPlayer player) || player.isSpectator()
            || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        var pos = event.getPos();
        var state = level.getBlockState(pos);
        if (!event.getItemStack().isEmpty()) {
            var turbine = coolingInlet(level, pos, state);
            if (turbine != null && FluidUtil.getFluidHandler(event.getItemStack()).isPresent()
                && (SolarConfig.settings().cooling().enabled() || !turbine.cooling().coolant().isEmpty())) {
                if (!canOperate(turbine, player)) {
                    showAccessDenied(player);
                    event.cancelWithResult(ItemInteractionResult.CONSUME);
                    return;
                }
                var tank = turbine.cooling().tank();
                if (!FluidUtil.interactWithFluidHandler(player, event.getHand(), tank)) {
                    var message = FluidUtil.getFluidContained(event.getItemStack())
                        .map(fluid -> tank.isFluidValid(0, fluid) ? "cooling_cannot_fill" : "cooling_wrong_tier")
                        .orElse("cooling_cannot_drain");
                    player.displayClientMessage(Component.translatable("screen.solar_chimney." + message), true);
                }
                event.cancelWithResult(ItemInteractionResult.CONSUME);
            }
            return;
        }
        if (player.isShiftKeyDown()) {
            return;
        }
        // The turbine and hatch already provide their own block interactions.
        if (state.is(ModContent.TURBINE.get()) || state.is(ModContent.SERVICE_HATCH.get())) {
            return;
        }
        var turbine = find(level, pos, state);
        if (turbine != null) {
            TurbineBlock.openMenu(level, player, turbine, pos);
            event.cancelWithResult(ItemInteractionResult.CONSUME);
        }
    }

    @Nullable
    static TurbineEntity coolingInlet(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.is(ModContent.TURBINE.get())) {
            return loadedTurbine(level, pos);
        }
        if (state.is(ModContent.SERVICE_HATCH.get())) {
            return ServiceHatchBlock.turbineAt(level, pos, state, null);
        }
        if (state.is(ConcentratorAssembly.CASINGS)) {
            for (var direction : Direction.Plane.HORIZONTAL) {
                var turbine = loadedTurbine(level, pos.relative(direction));
                if (turbine != null) {
                    return turbine;
                }
            }
        }
        return null;
    }

    @Nullable
    static TurbineEntity find(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.is(ModContent.TURBINE.get())) {
            return loadedTurbine(level, pos);
        }
        if (state.is(ModContent.SERVICE_HATCH.get())) {
            return ServiceHatchBlock.turbineAt(level, pos, state, null);
        }
        if (state.is(MirrorField.HELIOSTATS) || state.is(ModContent.GANTRY.get())) {
            var mirror = state.is(MirrorField.HELIOSTATS) ? pos : supportedMirror(level, pos);
            if (mirror != null) {
                var turbine = findNearest(level, pos, state, mirror.getY() - MirrorField.ELEVATION,
                    mirror.getY() - MirrorField.ELEVATION, SolarConfig.settings().maxRadius() + 2);
                if (turbine != null) {
                    return turbine;
                }
            }
        }
        if (state.is(ConcentratorAssembly.CASINGS) || isColumnBlock(level, state)) {
            int reach = state.is(ConcentratorAssembly.CASINGS) ? 1 : 0;
            var turbine = findNearest(level, pos, state, pos.getY() - SolarConfig.settings().maxHeight(), pos.getY(), reach);
            if (turbine != null) {
                return turbine;
            }
        }
        if (state.is(SolarStructure.COLLECTORS)) {
            return findNearest(level, pos, state, pos.getY() - 1, pos.getY() - 1, SolarConfig.settings().maxRadius());
        }
        return null;
    }

    @Nullable
    private static TurbineEntity findNearest(ServerLevel level, BlockPos pos, BlockState state, int minY, int maxY, int reach) {
        TurbineEntity nearest = null;
        double closest = Double.POSITIVE_INFINITY;
        var candidate = new BlockPos.MutableBlockPos();
        minY = Math.max(minY, level.getMinBuildHeight());
        for (int y = maxY; y >= minY; y--) {
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++) {
                    candidate.set(pos.getX() + x, y, pos.getZ() + z);
                    double distance = candidate.distSqr(pos);
                    if (distance >= closest) {
                        continue;
                    }
                    var turbine = loadedTurbine(level, candidate);
                    if (turbine != null && includes(level, turbine, pos, state)) {
                        nearest = turbine;
                        closest = distance;
                    }
                }
            }
        }
        return nearest;
    }

    static boolean includes(ServerLevel level, TurbineEntity turbine, BlockPos pos, BlockState state) {
        var origin = turbine.getBlockPos();
        if (pos.equals(origin)) {
            return state.is(ModContent.TURBINE.get());
        }
        if (state.is(ModContent.SERVICE_HATCH.get())) {
            return ServiceHatchBlock.turbineAt(level, pos, state, null) == turbine;
        }
        if (state.is(MirrorField.HELIOSTATS) && includesMirror(level, origin, pos, state)) {
            return true;
        }
        if (state.is(ModContent.GANTRY.get())) {
            var mirror = supportedMirror(level, pos);
            if (mirror != null && includesMirror(level, origin, mirror, level.getBlockState(mirror))) {
                return true;
            }
        }

        int height = pos.getY() - origin.getY();
        if (height < 0 || height > SolarConfig.settings().maxHeight()) {
            return false;
        }
        int ring = Math.max(Math.abs(pos.getX() - origin.getX()), Math.abs(pos.getZ() - origin.getZ()));
        var status = turbine.getStatus();
        if (ring == 0) {
            return height <= status.height() && isColumnBlock(level, state);
        }
        if (ring == 1 && height <= status.height() && status.usesMirrors() && state.is(ConcentratorAssembly.CASINGS)) {
            return true;
        }
        return height == 1 && !status.usesMirrors() && status.height() > 0 && state.is(SolarStructure.COLLECTORS)
            && ring <= Math.min(status.radius() + 1, SolarConfig.settings().maxRadius());
    }

    private static boolean includesMirror(ServerLevel level, BlockPos origin, BlockPos mirror, BlockState state) {
        int x = mirror.getX() - origin.getX();
        int z = mirror.getZ() - origin.getZ();
        int reach = Math.max(Math.abs(x), Math.abs(z));
        if (mirror.getY() - origin.getY() != MirrorField.ELEVATION || Math.abs(x) == Math.abs(z)
            || reach < MirrorField.MIN_REACH || reach > SolarConfig.settings().maxRadius() + 2) {
            return false;
        }
        Direction side = Math.abs(x) > Math.abs(z) ? (x > 0 ? Direction.EAST : Direction.WEST)
            : (z > 0 ? Direction.SOUTH : Direction.NORTH);
        return MirrorField.isAimedMirror(state, side) && level.getBlockState(origin.above()).is(MirrorField.RECEIVERS);
    }

    @Nullable
    private static BlockPos supportedMirror(ServerLevel level, BlockPos support) {
        for (int height = 1; height <= MirrorField.ELEVATION; height++) {
            var pos = support.above(height);
            var state = level.getBlockState(pos);
            if (state.is(MirrorField.HELIOSTATS)) {
                return pos;
            }
            if (!state.is(ModContent.GANTRY.get())) {
                return null;
            }
        }
        return null;
    }

    private static boolean isColumnBlock(ServerLevel level, BlockState state) {
        return state.is(MirrorField.RECEIVERS) || state.is(SolarStructure.SHAFTS)
            || SolarData.forResources(level.getServer().getResourceManager()).tiers().isTierBlock(state);
    }

    @Nullable
    private static TurbineEntity loadedTurbine(ServerLevel level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).is(ModContent.TURBINE.get())
            && level.getBlockEntity(pos) instanceof TurbineEntity turbine ? turbine : null;
    }
}
