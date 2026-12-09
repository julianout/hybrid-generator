package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

final class TurbineEntity extends BlockEntity {
    private static final SolarStructure.Layout UNCHECKED = new SolarStructure.Layout(0, 0, 0, 0,
        SolarStructure.Reason.SHAFT_TOO_SHORT);

    private final IEnergyStorage output = new OutputEnergy();
    private SolarStructure.Layout layout = UNCHECKED;
    private SolarStructure.Status status = UNCHECKED.status(SolarStructure.Reason.SHAFT_TOO_SHORT, 0);
    @Nullable private SolarConfig.Settings settings;
    @Nullable private BlockCapabilityCache<IEnergyStorage, @Nullable Direction> targetCache;
    @Nullable private Direction cachedFace;
    @Nullable private BlockState cachedTargetState;
    private long checkedAt = Long.MIN_VALUE;
    private long budgetTick = Long.MIN_VALUE;
    // Amount already extracted or reserved for a receiver call during budgetTick.
    private int claimed;
    private int previousDelivery;
    private boolean pushing;

    TurbineEntity(BlockPos pos, BlockState state) {
        super(ModContent.TURBINE_ENTITY.get(), pos, state);
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, TurbineEntity turbine) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        turbine.prepareBudget(serverLevel);
        turbine.push(serverLevel, state.getValue(TurbineBlock.FACING));
        boolean active = turbine.status.potentialFePerTick() > 0;
        BlockState current = turbine.getBlockState();
        if (!turbine.isRemoved() && current.getValue(TurbineBlock.ACTIVE) != active) {
            serverLevel.setBlock(pos, current.setValue(TurbineBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
        }
    }

    IEnergyStorage getEnergyOutput() {
        return output;
    }

    SolarStructure.Status getStatus() {
        ServerLevel serverLevel = operationalLevel();
        if (serverLevel != null) {
            prepareBudget(serverLevel);
        }
        // Player menus may poll before block entities tick. Show the previous complete tick.
        return status.withDelivered(status.potentialFePerTick() == 0 ? 0 : previousDelivery);
    }

    void invalidateStructure() {
        checkedAt = Long.MIN_VALUE;
    }

    private void prepareBudget(ServerLevel level) {
        long now = level.getGameTime();
        SolarConfig.Settings configured = SolarConfig.settings();
        if (budgetTick == now && settings == configured && checkedAt != Long.MIN_VALUE) {
            return;
        }
        int delivered = status.deliveredFePerTick();
        if (budgetTick != now) {
            previousDelivery = budgetTick == now - 1 ? delivered : 0;
            budgetTick = now;
            claimed = 0;
            delivered = 0;
        }
        if (settings != configured || checkedAt == Long.MIN_VALUE || now < checkedAt
            || now - checkedAt >= configured.rescanTicks() || !SolarStructure.isLoaded(level, worldPosition, layout.radius())) {
            settings = configured;
            layout = SolarStructure.scan(level, worldPosition, configured);
            checkedAt = now;
        }
        status = SolarStructure.evaluate(level, worldPosition, layout, configured).withDelivered(delivered);
    }

    private void push(ServerLevel level, Direction face) {
        int offer = remaining();
        BlockPos targetPos = worldPosition.relative(face);
        if (offer == 0 || pushing || !level.hasChunkAt(targetPos)) {
            return;
        }
        BlockState targetState = level.getBlockState(targetPos);
        if (targetCache == null || face != cachedFace || targetState != cachedTargetState) {
            // Ordinary blocks can provide FE without a block entity to invalidate capabilities on removal.
            cachedFace = face;
            cachedTargetState = targetState;
            targetCache = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, targetPos, face.getOpposite(),
                () -> !isRemoved() && cachedFace == face && cachedTargetState == targetState, () -> {});
        }
        IEnergyStorage target = targetCache.getCapability();
        if (target == null || !target.canReceive()) {
            return;
        }

        // Reserve before calling the neighbor, whose implementation may query our own capability.
        claimed += offer;
        pushing = true;
        try {
            int accepted = Math.clamp(target.receiveEnergy(offer, false), 0, offer);
            claimed -= offer - accepted;
            if (accepted > 0) {
                status = status.withDelivered(status.deliveredFePerTick() + accepted);
            }
        } finally {
            pushing = false;
        }
    }

    private int remaining() {
        return Math.max(0, status.potentialFePerTick() - claimed);
    }

    @Nullable
    private ServerLevel operationalLevel() {
        if (level instanceof ServerLevel serverLevel && !isRemoved() && serverLevel.getServer().isSameThread()) {
            return serverLevel;
        }
        return null;
    }

    private final class OutputEnergy implements IEnergyStorage {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            return 0;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            ServerLevel serverLevel = operationalLevel();
            if (serverLevel == null || maxExtract <= 0) {
                return 0;
            }
            prepareBudget(serverLevel);
            int extraction = Math.min(maxExtract, remaining());
            if (!simulate && extraction > 0) {
                claimed += extraction;
                status = status.withDelivered(status.deliveredFePerTick() + extraction);
            }
            return extraction;
        }

        @Override
        public int getEnergyStored() {
            ServerLevel serverLevel = operationalLevel();
            if (serverLevel == null) {
                return 0;
            }
            prepareBudget(serverLevel);
            return remaining();
        }

        @Override
        public int getMaxEnergyStored() {
            return SolarConfig.settings().maxOutput();
        }

        @Override
        public boolean canExtract() {
            return true;
        }

        @Override
        public boolean canReceive() {
            return false;
        }
    }
}
