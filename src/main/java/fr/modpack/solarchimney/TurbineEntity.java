package fr.modpack.solarchimney;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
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
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

final class TurbineEntity extends BlockEntity {
    private static final SolarStructure.Layout UNCHECKED = SolarStructure.Layout.empty(SolarStructure.Reason.SHAFT_TOO_SHORT);

    private final IEnergyStorage output = new OutputEnergy();
    private final TurbineCooling cooling = new TurbineCooling(this::setChanged, this::acceptsCoolant);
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
            markProductionChanged();
        }
    };
    private final ItemStackHandler fuelReturns = new ItemStackHandler(1) {
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return pushing || isRemoved() ? ItemStack.EMPTY : super.extractItem(slot, amount, simulate);
        }

        @Override protected void onContentsChanged(int slot) { markProductionChanged(); }
    };
    private final IItemHandler fuelInlet = new ItemPort(fuelSlot, true, this::acceptsAutomatedFuel);
    private final IItemHandler fuelOutlet = new ItemPort(fuelReturns, false);
    private final GeneratorUpgrades upgradeSlot = new GeneratorUpgrades(GeneratorUpgrades.Support.ALL,
        () -> getStatus().tier().number(), this::markProductionChanged);
    private UpgradeCards.Effects upgrades = UpgradeCards.Effects.NONE;
    private SolarStructure.Layout layout = UNCHECKED;
    private SolarStructure.Status status = UNCHECKED.status(SolarStructure.Reason.SHAFT_TOO_SHORT, 0);
    private List<BlockPos> mirrorBeams = List.of();
    private int housingLayers;
    private int housingColor = ShaftTiers.BASE_COLOR;
    private int housingTier = 1;
    private int lensLoad;
    private float lensIntensity;
    private boolean assemblyComplete;
    @Nullable private UUID owner;
    @Nullable private SolarConfig.Settings settings;
    @Nullable private ResourceManager resourcesUsed;
    @Nullable private SolarData data;
    @Nullable private Fuels.Heat burning;
    @Nullable private Fuels.Heat offeredFuel;
    private int burnTicks;
    private int fuelCostRemainder;
    private int storedEnergy;
    private boolean productionChanged;
    private boolean spentFuelThisTick;
    private boolean burnedLastTick;
    @Nullable private BlockCapabilityCache<IEnergyStorage, @Nullable Direction> targetCache;
    @Nullable private BlockPos cachedTarget;
    @Nullable private BlockState cachedTargetState;
    @Nullable private Direction checkedFace;
    private long checkedAt = Long.MIN_VALUE;
    private long nextStructureCheck;
    private long budgetTick = Long.MIN_VALUE;
    // Amount already extracted or reserved for a receiver call during budgetTick.
    private int claimed;
    private int discharged;
    private int previousGeneration;
    private int previousDischarge;
    private int previousDelivery;
    private boolean pushing;
    private float oldRotorAngle;
    private float rotorAngle;
    private float rotorSpeed;
    private float oldRotorSpeed;

    TurbineEntity(BlockPos pos, BlockState state) {
        super(ModContent.TURBINE_ENTITY.get(), pos, state);
    }

    static void clientTick(Level level, BlockPos pos, BlockState state, TurbineEntity turbine) {
        boolean active = state.getValue(TurbineBlock.ACTIVE);
        turbine.lensIntensity += (turbine.lensLoad / 8F - turbine.lensIntensity) * .18F;
        turbine.oldRotorSpeed = turbine.rotorSpeed;
        turbine.rotorSpeed += ((active ? 12F : 0F) - turbine.rotorSpeed) * (active ? .15F : .11F);
        if (turbine.rotorSpeed < .04F) turbine.rotorSpeed = 0F;
        turbine.oldRotorAngle = turbine.rotorAngle;
        turbine.rotorAngle = (turbine.rotorAngle + turbine.rotorSpeed) % 360F;
    }

    float rotorAngle(float partialTick) {
        return oldRotorAngle + rotorSpeed * partialTick;
    }

    float lensIntensity() {
        return lensIntensity;
    }

    float rotorActivity(float partialTick) {
        return net.minecraft.util.Mth.lerp(partialTick, oldRotorSpeed, rotorSpeed) / 12F;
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
        turbine.chargeStorage();
        var field = turbine.layout.mirrorField();
        List<BlockPos> beams = field != null && turbine.status.reason() == SolarStructure.Reason.GENERATING
            ? field.rays() : List.of();
        boolean beamsChanged = !beams.equals(turbine.mirrorBeams);
        turbine.mirrorBeams = beams;
        int layers = turbine.layout.assembly().layers();
        int color = layers == 0 ? ShaftTiers.BASE_COLOR : turbine.status.tier().color();
        int tier = layers == 0 ? 1 : turbine.status.tier().number();
        boolean housingChanged = turbine.housingLayers != layers || turbine.housingColor != color || turbine.housingTier != tier;
        turbine.housingLayers = layers;
        turbine.housingColor = color;
        turbine.housingTier = tier;
        boolean complete = StarterAssembly.hasCompletedStructure(turbine.status, 4 * SolarConfig.settings().minRadius());
        boolean assemblyChanged = turbine.assemblyComplete != complete;
        turbine.assemblyComplete = complete;
        boolean active = turbine.status.reason() == SolarStructure.Reason.GENERATING
            || turbine.status.reason() == SolarStructure.Reason.FUEL_GENERATING
            && (turbine.spentFuelThisTick || turbine.burnedLastTick);
        // Sample a completed tick (including cable pulls and buffer charging).
        // Stagger the samples and only send changes of at least one eighth.
        if (!active || layers < 2 || (serverLevel.getGameTime() + pos.asLong()) % 10 == 0) {
            int load = !active || layers < 2 ? 0 : Math.clamp(Math.round(
                8F * turbine.previousGeneration / Math.max(1, turbine.status.potentialFePerTick())), 0, 8);
            housingChanged |= turbine.lensLoad != load;
            turbine.lensLoad = load;
        }
        if (active) {
            turbine.animateExhaust(serverLevel);
        }
        BlockState current = turbine.getBlockState();
        if (current.getValue(TurbineBlock.ACTIVE) != active) {
            serverLevel.setBlock(pos, current.setValue(TurbineBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
        } else if (beamsChanged || housingChanged || assemblyChanged) {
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

    int housingTier() {
        return housingTier;
    }

    boolean assemblyComplete() {
        return assemblyComplete;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putLongArray("MirrorBeams", mirrorBeams.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putInt("HousingLayers", housingLayers);
        tag.putInt("HousingColor", housingColor);
        tag.putInt("HousingTier", housingTier);
        tag.putByte("LensLoad", (byte) lensLoad);
        tag.putBoolean("AssemblyComplete", assemblyComplete);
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
        housingTier = Math.clamp(tag.getInt("HousingTier"), 1, SolarConfig.SHAFT_LIMIT + 1);
        lensLoad = Math.clamp(tag.getByte("LensLoad"), 0, 8);
        assemblyComplete = tag.getBoolean("AssemblyComplete");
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

    ItemStackHandler fuelReturns() { return fuelReturns; }

    IItemHandler fuelPort(@Nullable Direction face) {
        return face == Direction.DOWN ? fuelOutlet : fuelInlet;
    }

    // Keep the manual slot usable for staging an upgrade or emptying an old installation.
    private boolean acceptsAutomatedFuel(ItemStack stack) {
        var serverLevel = operationalLevel();
        if (serverLevel == null || !serverLevel.hasChunkAt(worldPosition)) return false;
        var definitions = serverData(serverLevel);
        var fuel = definitions.fuels().find(stack);
        if (fuel == null) return false;
        if (fuel.minimumTier() == 1) return true;

        // A shaft may have been removed since the last full layout scan. Check only the
        // required stages so simulated inserts never have to advance the energy budget.
        var shaft = worldPosition.mutable().move(Direction.UP);
        int receiver = serverLevel.getBlockState(shaft).is(MirrorField.RECEIVERS) ? 1 : 0;
        if (receiver + fuel.minimumTier() - 1 > SolarConfig.settings().maxHeight()) return false;
        if (receiver != 0) shaft.move(Direction.UP);
        for (int section = 0; section < fuel.minimumTier() - 1; section++) {
            var stage = definitions.tiers().atSection(section);
            if (stage == null || !serverLevel.getBlockState(shaft).is(stage.blocks())) return false;
            shaft.move(Direction.UP);
        }
        return true;
    }

    GeneratorUpgrades upgradeSlot() {
        return upgradeSlot;
    }

    void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    @Nullable UUID owner() {
        return owner;
    }

    private void markProductionChanged() {
        productionChanged = true;
        setChanged();
    }

    UpgradeCards.Effects upgradeEffects() {
        var serverLevel = operationalLevel();
        if (serverLevel != null) {
            prepareBudget(serverLevel);
        }
        return upgrades;
    }

    int bufferedEnergy() {
        return storedEnergy;
    }

    int generatedFePerTick() {
        var serverLevel = operationalLevel();
        if (serverLevel != null) prepareBudget(serverLevel);
        return previousGeneration;
    }

    int dischargedFePerTick() {
        var serverLevel = operationalLevel();
        if (serverLevel != null) prepareBudget(serverLevel);
        return previousDischarge;
    }

    TurbineCooling cooling() {
        return cooling;
    }

    private boolean acceptsCoolant(FluidStack fluid) {
        var serverLevel = operationalLevel();
        return serverLevel != null && SolarConfig.settings().cooling().enabled()
            && serverData(serverLevel).coolants().find(fluid, getStatus().tier().number()) != null;
    }

    boolean incompatibleCoolant() {
        var fluid = cooling.coolant();
        return SolarConfig.settings().cooling().enabled() && !fluid.isEmpty() && !acceptsCoolant(fluid);
    }

    int coolantTint() {
        var serverLevel = operationalLevel();
        return serverLevel == null ? -1 : serverData(serverLevel).coolants().color(cooling.coolant(), getStatus().tier().number());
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
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.put("FuelSlot", fuelSlot.serializeNBT(registries));
        if (!fuelReturns.getStackInSlot(0).isEmpty()) tag.put("FuelReturns", fuelReturns.serializeNBT(registries));
        upgradeSlot.save(tag, registries);
        var savedCooling = cooling.save(registries);
        if (!savedCooling.isEmpty()) {
            tag.put("Cooling", savedCooling);
        }
        if (storedEnergy > 0) {
            tag.putInt("StoredEnergy", storedEnergy);
        }
        if (fuelCostRemainder > 0) {
            tag.putInt("FuelCostRemainder", fuelCostRemainder);
        }
        if (burning != null && burnTicks > 0) {
            Fuels.Heat.CODEC.codec().encodeStart(NbtOps.INSTANCE, burning).result().ifPresent(heat -> tag.put("FuelHeat", heat));
            tag.putInt("FuelTicks", burnTicks);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        if (tag.contains("FuelSlot", CompoundTag.TAG_COMPOUND)) {
            fuelSlot.deserializeNBT(registries, tag.getCompound("FuelSlot"));
        }
        fuelReturns.setStackInSlot(0, ItemStack.EMPTY);
        if (tag.contains("FuelReturns", CompoundTag.TAG_COMPOUND)) {
            fuelReturns.deserializeNBT(registries, tag.getCompound("FuelReturns"));
        }
        upgradeSlot.load(tag, registries);
        cooling.load(registries, tag.getCompound("Cooling"));
        storedEnergy = Math.max(0, tag.getInt("StoredEnergy"));
        fuelCostRemainder = Math.clamp(tag.getInt("FuelCostRemainder"), 0, 99);
        productionChanged = true;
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
        return status.withDelivered(previousDelivery);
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
        double y = worldPosition.getY() + layout.height() + (housingLayers >= 2 ? 1.5 : 1.04);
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
            && checkedAt != Long.MIN_VALUE && checkedFace == face && !productionChanged) {
            return;
        }
        SolarData configuredData = serverData(level);
        int delivered = status.deliveredFePerTick();
        if (budgetTick != now) {
            // Settle an outstanding tick even after chunk unload, without displaying stale readings.
            int generated = cooling.tick(configured.cooling(), configuredData.coolants());
            previousGeneration = budgetTick == now - 1 ? generated : 0;
            previousDischarge = budgetTick == now - 1 ? discharged : 0;
            previousDelivery = budgetTick == now - 1 ? delivered : 0;
            burnedLastTick = budgetTick == now - 1 && spentFuelThisTick;
            budgetTick = now;
            claimed = 0;
            discharged = 0;
            delivered = 0;
            spentFuelThisTick = false;
            offeredFuel = null;
        }
        if (checkedFace != face) {
            if (checkedFace == null) {
                level.invalidateCapabilities(worldPosition.relative(face).above());
            }
            // Both the old and new side grilles can be cached across a rotation.
            for (var side : Direction.Plane.HORIZONTAL) {
                level.invalidateCapabilities(worldPosition.relative(side));
            }
            checkedFace = face;
            invalidateStructure();
        }
        boolean refreshUpgrades = settings != configured || productionChanged;
        int previousTier = layout.tier().number();
        if (settings != configured || checkedAt == Long.MIN_VALUE || now < checkedAt
            || now >= nextStructureCheck || !SolarStructure.isLoaded(level, worldPosition, layout.radius())) {
            settings = configured;
            layout = SolarStructure.scan(level, worldPosition, configured, configuredData.tiers(), layout.mirrorField());
            checkedAt = now;
            // Stagger periodic checks even when neighbouring turbines were loaded in the same tick.
            int interval = configured.rescanTicks();
            int phase = Math.floorMod(HashCommon.murmurHash3(worldPosition.asLong()), interval);
            int delay = Math.floorMod(phase - Math.floorMod(now, interval) - 1, interval) + 1;
            nextStructureCheck = now + delay;
        }
        if (refreshUpgrades || previousTier != layout.tier().number()) {
            upgrades = upgradeSlot.effects(configured, layout.tier().number());
        }
        var solar = SolarStructure.evaluate(level, worldPosition, layout, configured);
        if (solar.reason() == SolarStructure.Reason.NO_SUNLIGHT) {
            solar = useFuel(solar, configured);
        } else if (!spentFuelThisTick) {
            offeredFuel = null;
        }
        int boosted = upgrades.boost(solar.potentialFePerTick());
        int cooledOutput = (int) (boosted * (long) cooling.productionPercent(configured.cooling()) / 100);
        status = solar.withRates(boosted > 0 ? Math.max(1, cooledOutput) : 0, delivered);
        productionChanged = false;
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
        if (burnTicks == 0 && !fuelReturns.insertItem(0, fuelRemainder(), true).isEmpty()) {
            return layout.status(SolarStructure.Reason.FUEL_OUTPUT_FULL, 0);
        }
        int power = Math.min(configured.maxOutput(layout.tier().number()), offeredFuel.output());
        return layout.status(power > 0 ? SolarStructure.Reason.FUEL_GENERATING : SolarStructure.Reason.OUTPUT_DISABLED, power);
    }

    private void spendFuel() {
        if (status.reason() == SolarStructure.Reason.FUEL_GENERATING && offeredFuel != null && !spentFuelThisTick) {
            spentFuelThisTick = true;
            if (burnTicks == 0) {
                var remainder = fuelRemainder();
                fuelSlot.extractItem(0, 1, false);
                fuelReturns.insertItem(0, remainder, false);
                burning = offeredFuel;
                burnTicks = burning.duration();
            }
            fuelCostRemainder += 100 - upgrades.fuelSavingPercent();
            if (fuelCostRemainder >= 100) {
                burnTicks--;
                fuelCostRemainder -= 100;
            }
            setChanged();
        }
    }

    private ItemStack fuelRemainder() {
        var stack = fuelSlot.getStackInSlot(0);
        return stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1).getCraftingRemainingItem();
    }

    private void chargeStorage() {
        int charge = Math.min(remaining(), Math.max(0, upgrades.storageFe() - storedEnergy));
        if (charge > 0) {
            claimed += charge;
            storedEnergy += charge;
            cooling.recordGeneration(charge, status.tier().number());
            spendFuel();
        }
    }

    private void recordDelivery(int generated, int buffered) {
        if (generated > 0) {
            cooling.recordGeneration(generated, status.tier().number());
            spendFuel();
        }
        if (buffered > 0) {
            discharged = (int) Math.min(Integer.MAX_VALUE, discharged + (long) buffered);
            setChanged();
        }
        int delivered = (int) Math.min(Integer.MAX_VALUE, status.deliveredFePerTick() + (long) generated + buffered);
        status = status.withDelivered(delivered);
    }

    private void push(ServerLevel level, Direction face) {
        int direct = remaining();
        int buffered = Math.min(Integer.MAX_VALUE - direct, dischargeableEnergy());
        int offer = direct + buffered;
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
        claimed += direct;
        storedEnergy -= buffered;
        pushing = true;
        int accepted = 0;
        try {
            accepted = Math.clamp(target.receiveEnergy(offer, false), 0, offer);
        } finally {
            pushing = false;
            claimed -= direct - Math.min(accepted, direct);
            storedEnergy += buffered - Math.max(0, accepted - direct);
        }
        if (accepted > 0) {
            recordDelivery(Math.min(accepted, direct), Math.max(0, accepted - direct));
        }
    }

    private int remaining() {
        return Math.max(0, status.potentialFePerTick() - claimed);
    }

    private int dischargeableEnergy() {
        return layout.problem() == null && status.reason() != SolarStructure.Reason.REDSTONE_DISABLED ? storedEnergy : 0;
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
            int direct = Math.min(maxExtract, remaining());
            int buffered = Math.min(maxExtract - direct, dischargeableEnergy());
            if (!simulate && direct + buffered > 0) {
                claimed += direct;
                storedEnergy -= buffered;
                recordDelivery(direct, buffered);
            }
            return direct + buffered;
        }

        @Override
        public int getEnergyStored() {
            ServerLevel serverLevel = operationalLevel();
            if (serverLevel == null) {
                return 0;
            }
            prepareBudget(serverLevel);
            return (int) Math.min(Integer.MAX_VALUE, remaining() + (long) dischargeableEnergy());
        }

        @Override
        public int getMaxEnergyStored() {
            var serverLevel = operationalLevel();
            if (serverLevel != null) {
                prepareBudget(serverLevel);
            }
            int capacity = Math.max(upgrades.storageFe(), storedEnergy);
            int generation = Math.max(SolarConfig.settings().maxOutput(), status.potentialFePerTick());
            return (int) Math.min(Integer.MAX_VALUE, capacity + (long) generation);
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
