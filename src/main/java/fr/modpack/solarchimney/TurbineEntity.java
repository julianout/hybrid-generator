package fr.modpack.solarchimney;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

final class TurbineEntity extends BlockEntity {
    private static final SolarStructure.Layout UNCHECKED = SolarStructure.Layout.empty(SolarStructure.Reason.SHAFT_TOO_SHORT);

    private final IEnergyStorage output = new OutputEnergy();
    private final ItemStackHandler fuelSlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return !isRemoved() && level instanceof ServerLevel serverLevel && serverData(serverLevel).fuels().find(stack) != null;
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return pushing || isRemoved() ? stack : super.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return pushing || isRemoved() ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
        }

        @Override
        protected void onContentsChanged(int slot) {
            fuelChanged = true;
            setChanged();
        }
    };
    private SolarStructure.Layout layout = UNCHECKED;
    private SolarStructure.Status status = UNCHECKED.status(SolarStructure.Reason.SHAFT_TOO_SHORT, 0);
    private List<BlockPos> mirrorBeams = List.of();
    private int housingLayers;
    private int housingColor = ShaftTiers.BASE_COLOR;
    @Nullable private SolarConfig.Settings settings;
    @Nullable private ResourceManager resourcesUsed;
    @Nullable private SolarData data;
    @Nullable private Fuels.Heat burning;
    @Nullable private Fuels.Heat offeredFuel;
    private int burnTicks;
    private boolean fuelChanged;
    private boolean spentFuelThisTick;
    private boolean burnedLastTick;
    @Nullable private BlockCapabilityCache<IEnergyStorage, @Nullable Direction> targetCache;
    @Nullable private BlockPos cachedTarget;
    @Nullable private BlockState cachedTargetState;
    @Nullable private Direction checkedFace;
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
        if (turbine.isRemoved()) {
            return;
        }
        var field = turbine.layout.mirrorField();
        List<BlockPos> beams = field != null && turbine.status.reason() == SolarStructure.Reason.GENERATING
            ? field.rays() : List.of();
        boolean beamsChanged = !beams.equals(turbine.mirrorBeams);
        turbine.mirrorBeams = beams;
        int layers = turbine.layout.assembly().layers();
        int color = layers == 0 ? ShaftTiers.BASE_COLOR : turbine.status.tier().color();
        boolean housingChanged = turbine.housingLayers != layers || turbine.housingColor != color;
        turbine.housingLayers = layers;
        turbine.housingColor = color;
        boolean active = turbine.status.reason() == SolarStructure.Reason.GENERATING
            || turbine.status.reason() == SolarStructure.Reason.FUEL_GENERATING
            && (turbine.spentFuelThisTick || turbine.burnedLastTick);
        if (active) {
            turbine.animateExhaust(serverLevel);
        }
        BlockState current = turbine.getBlockState();
        if (current.getValue(TurbineBlock.ACTIVE) != active) {
            serverLevel.setBlock(pos, current.setValue(TurbineBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
        } else if (beamsChanged || housingChanged) {
            serverLevel.sendBlockUpdated(pos, current, current, Block.UPDATE_CLIENTS);
        }
    }

    List<BlockPos> mirrorBeams() {
        return mirrorBeams;
    }

    int housingLayers() {
        return housingLayers;
    }

    int housingColor() {
        return housingColor;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putLongArray("MirrorBeams", mirrorBeams.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putInt("HousingLayers", housingLayers);
        tag.putInt("HousingColor", housingColor);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        mirrorBeams = Arrays.stream(tag.getLongArray("MirrorBeams")).limit(4).mapToObj(BlockPos::of).toList();
        housingLayers = Math.clamp(tag.getInt("HousingLayers"), 0, SolarConfig.SHAFT_LIMIT + 1);
        housingColor = tag.getInt("HousingColor") & 0xFFFFFF;
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    IEnergyStorage getEnergyOutput() {
        return output;
    }

    ItemStackHandler fuelSlot() {
        return fuelSlot;
    }

    int fuelProgress() {
        return burning == null ? 0 : (int) (1_000L * burnTicks / burning.duration());
    }

    @Nullable Fuels.Heat fuelInfo() {
        return burnTicks > 0 ? burning : data == null ? null : data.fuels().find(fuelSlot.getStackInSlot(0));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("FuelSlot", fuelSlot.serializeNBT(registries));
        if (burning != null && burnTicks > 0) {
            Fuels.Heat.CODEC.codec().encodeStart(NbtOps.INSTANCE, burning).result().ifPresent(heat -> tag.put("FuelHeat", heat));
            tag.putInt("FuelTicks", burnTicks);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("FuelSlot", CompoundTag.TAG_COMPOUND)) {
            fuelSlot.deserializeNBT(registries, tag.getCompound("FuelSlot"));
        }
        burning = tag.contains("FuelHeat")
            ? Fuels.Heat.CODEC.codec().parse(NbtOps.INSTANCE, tag.get("FuelHeat")).result().orElse(null) : null;
        burnTicks = burning == null ? 0 : Math.clamp(tag.getInt("FuelTicks"), 0, burning.duration());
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

    private void animateExhaust(ServerLevel level) {
        long clock = level.getGameTime() + worldPosition.asLong();
        if (clock % 5 != 0 || level.players().isEmpty() || data == null) {
            return;
        }
        var random = level.getRandom();
        double x = worldPosition.getX() + 0.38 + random.nextDouble() * 0.24;
        double y = worldPosition.getY() + layout.height() + 1.04;
        double z = worldPosition.getZ() + 0.38 + random.nextDouble() * 0.24;
        boolean burningFuel = status.reason() == SolarStructure.Reason.FUEL_GENERATING;
        level.sendParticles(burningFuel ? ParticleTypes.LARGE_SMOKE : ParticleTypes.CLOUD,
            x, y, z, 0, (random.nextDouble() - 0.5) * 0.035, 0.065, (random.nextDouble() - 0.5) * 0.035, 1);
        if (clock % 15 == 0) {
            var stage = data.tiers().atSection(layout.tier().number() - 2);
            var heat = burningFuel && offeredFuel != null ? offeredFuel.particles() : stage != null ? stage.heat() : null;
            if (heat != null) {
                level.sendParticles(heat, x, y - 0.025, z, 0, 0, 0.07, 0, 1);
            }
        }
    }

    private void prepareBudget(ServerLevel level) {
        long now = level.getGameTime();
        SolarConfig.Settings configured = SolarConfig.settings();
        ResourceManager resources = level.getServer().getResourceManager();
        Direction face = getBlockState().getValue(TurbineBlock.FACING);
        if (budgetTick == now && settings == configured && resourcesUsed == resources
            && checkedAt != Long.MIN_VALUE && checkedFace == face && !fuelChanged) {
            return;
        }
        int delivered = status.deliveredFePerTick();
        if (budgetTick != now) {
            previousDelivery = budgetTick == now - 1 ? delivered : 0;
            burnedLastTick = budgetTick == now - 1 && spentFuelThisTick;
            budgetTick = now;
            claimed = 0;
            delivered = 0;
            spentFuelThisTick = false;
            offeredFuel = null;
        }
        SolarData configuredData = serverData(level);
        if (checkedFace != face) {
            if (checkedFace != null) {
                level.invalidateCapabilities(worldPosition.relative(checkedFace));
            }
            level.invalidateCapabilities(worldPosition.relative(face));
            checkedFace = face;
            invalidateStructure();
        }
        if (settings != configured || checkedAt == Long.MIN_VALUE || now < checkedAt
            || now - checkedAt >= configured.rescanTicks() || !SolarStructure.isLoaded(level, worldPosition, layout.radius())) {
            settings = configured;
            layout = SolarStructure.scan(level, worldPosition, configured, configuredData.tiers());
            checkedAt = now;
        }
        var solar = SolarStructure.evaluate(level, worldPosition, layout, configured);
        if (solar.reason() == SolarStructure.Reason.NO_SUNLIGHT) {
            solar = useFuel(solar, configured);
        } else if (!spentFuelThisTick) {
            offeredFuel = null;
        }
        status = solar.withDelivered(delivered);
        fuelChanged = false;
    }

    private SolarData serverData(ServerLevel level) {
        var resources = level.getServer().getResourceManager();
        if (data == null || resourcesUsed != resources) {
            data = SolarData.forResources(resources);
            resourcesUsed = resources;
            invalidateStructure();
        }
        return data;
    }

    private SolarStructure.Status useFuel(SolarStructure.Status solar, SolarConfig.Settings configured) {
        if (!spentFuelThisTick) {
            offeredFuel = fuelInfo();
        }
        if (offeredFuel == null) {
            return solar;
        }
        if (layout.tier().number() < offeredFuel.minimumTier()) {
            return layout.status(SolarStructure.Reason.FUEL_TIER_TOO_LOW, 0);
        }
        int power = Math.min(configured.maxOutput(), offeredFuel.output());
        return layout.status(power > 0 ? SolarStructure.Reason.FUEL_GENERATING : SolarStructure.Reason.OUTPUT_DISABLED, power);
    }

    private void recordDelivery(int accepted) {
        if (accepted <= 0) {
            return;
        }
        if (status.reason() == SolarStructure.Reason.FUEL_GENERATING && offeredFuel != null && !spentFuelThisTick) {
            spentFuelThisTick = true;
            if (burnTicks == 0) {
                fuelSlot.extractItem(0, 1, false);
                burning = offeredFuel;
                burnTicks = burning.duration();
            }
            burnTicks--;
            setChanged();
        }
        status = status.withDelivered(status.deliveredFePerTick() + accepted);
    }

    private void push(ServerLevel level, Direction face) {
        int offer = remaining();
        BlockPos targetPos = worldPosition.relative(face, layout.assembly().formed() ? 2 : 1);
        if (offer == 0 || pushing || !level.hasChunkAt(targetPos)) {
            return;
        }
        BlockState targetState = level.getBlockState(targetPos);
        if (targetCache == null || !targetPos.equals(cachedTarget) || targetState != cachedTargetState) {
            // Ordinary blocks can provide FE without a block entity to invalidate capabilities on removal.
            cachedTarget = targetPos;
            cachedTargetState = targetState;
            targetCache = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, targetPos, face.getOpposite(),
                () -> !isRemoved() && targetPos.equals(cachedTarget) && cachedTargetState == targetState, () -> {});
        }
        IEnergyStorage target = targetCache.getCapability();
        if (target == null || !target.canReceive()) {
            return;
        }

        // Reserve before calling the neighbor, whose implementation may query our own capability.
        claimed += offer;
        pushing = true;
        int accepted;
        try {
            accepted = Math.clamp(target.receiveEnergy(offer, false), 0, offer);
        } finally {
            pushing = false;
        }
        claimed -= offer - accepted;
        recordDelivery(accepted);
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
                recordDelivery(extraction);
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
