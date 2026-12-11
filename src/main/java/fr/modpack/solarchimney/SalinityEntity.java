package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

final class SalinityEntity extends BlockEntity {
    static final int CAPACITY = 4_000;
    static final int CHARGE_PER_SALT = 1_000;
    private static final int DISPLAY_STEPS = 16;
    private final WaterTank water = new WaterTank();
    private final BrineTank brine = new BrineTank();
    private final ItemStackHandler salts = new ItemStackHandler(1) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return stack.is(SalinityBlock.SALTS); }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    private final ItemStackHandler membrane = new ItemStackHandler(1) {
        @Override public boolean isItemValid(int slot, ItemStack stack) { return stack.is(SalinityBlock.MEMBRANES); }
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    private final IItemHandler saltInlet = new SaltInlet();
    private final IEnergyStorage output = new PowerOutput();
    private final GeneratorUpgrades upgrades = new GeneratorUpgrades(GeneratorUpgrades.Support.PRODUCTION, this::tier, this::setChanged);
    @Nullable private BlockCapabilityCache<IEnergyStorage, Direction> energyConnection;
    @Nullable private BlockCapabilityCache<IFluidHandler, Direction> brineConnection;
    @Nullable private Direction connectedFace;
    @Nullable private Direction connectedBrineFace;
    @Nullable private ResourceManager loadedResources;
    @Nullable private SalinityTiers definitions;
    @Nullable private SalinityTiers.Tier budgetTier;
    private long budgetTick = Long.MIN_VALUE;
    private long lastProduced = Long.MIN_VALUE;
    private int spent;
    private int budgetPower;
    private int lastOutput;
    private int charge;
    private int treatmentRemainder;
    private int treatmentDivisor;
    private boolean pushing;
    private int visualWater;
    private int visualBrine;
    private int visualTier;
    private int visualColor = SalinityTiers.BASE_COLOR;
    private float rotation;
    private float oldRotation;
    private float movement;
    private float oldMovement;

    SalinityEntity(BlockPos pos, BlockState state) {
        super(ModContent.BRINE_ENTITY.get(), pos, state);
    }

    Direction facing() { return getBlockState().getValue(TurbineBlock.FACING); }
    Direction outputFace() { return facing().getOpposite(); }
    Direction brineFace() { return facing().getCounterClockWise(); }
    FluidTank water() { return water; }
    IFluidHandler brine() { return brine; }
    int brineAmount() { return brine.getFluidAmount(); }
    ItemStackHandler salting() { return salts; }
    ItemStackHandler membrane() { return membrane; }
    IItemHandler saltInlet() { return saltInlet; }
    IEnergyStorage output() { return output; }
    GeneratorUpgrades upgrades() { return upgrades; }
    int charge() { return charge; }
    int capacityFe() {
        if (!(level instanceof ServerLevel server)) return 0;
        prepare(server);
        return spent + remaining();
    }
    float waterRatio() { return visualWater / (float) DISPLAY_STEPS; }
    float brineRatio() { return visualBrine / (float) DISPLAY_STEPS; }
    int tint() { return visualColor; }

    int tier() {
        if (!(level instanceof ServerLevel server)) return visualTier;
        var current = stage(server);
        return current == null ? 0 : current.number();
    }

    int production() {
        if (level == null) return 0;
        long now = level.getGameTime();
        return lastProduced == now || lastProduced == now - 1 ? lastOutput : 0;
    }

    Status status() {
        if (!(level instanceof ServerLevel server)) return Status.NO_WATER;
        var obstruction = obstruction(server, stage(server));
        if (obstruction != null) return obstruction;
        if (production() > 0) return Status.RUNNING;
        var face = outputFace();
        var target = worldPosition.relative(face);
        return server.hasChunkAt(target) && server.getCapability(Capabilities.EnergyStorage.BLOCK, target, face.getOpposite()) != null
            ? Status.NO_DEMAND : Status.DISCONNECTED;
    }

    private SalinityTiers tiers(ServerLevel level) {
        var resources = level.getServer().getResourceManager();
        if (resources != loadedResources || definitions == null) {
            loadedResources = resources;
            definitions = SolarData.forResources(resources).salinityTiers();
        }
        return definitions;
    }

    private @Nullable SalinityTiers.Tier stage(ServerLevel level) {
        var installed = membrane.getStackInSlot(0);
        return installed.isEmpty() || installed.is(SalinityBlock.MEMBRANES) ? tiers(level).forMembrane(installed) : null;
    }

    private @Nullable Status obstruction(ServerLevel level, @Nullable SalinityTiers.Tier tier) {
        if (level.hasNeighborSignal(worldPosition)) return Status.REDSTONE;
        if (tier == null) return tiers(level).tiers().isEmpty() ? Status.DISABLED : Status.INVALID_MEMBRANE;
        if (brine.getSpace() == 0) return Status.BRINE_FULL;
        if (water.isEmpty()) return Status.NO_WATER;
        if (saltAvailable() == 0) return Status.NO_SALT;
        return null;
    }

    private void prepare(ServerLevel level) {
        long now = level.getGameTime();
        if (budgetTick != now) {
            budgetTick = now;
            spent = 0;
        }
        var tier = stage(level);
        if (spent != 0) {
            if (tier != budgetTier || level.hasNeighborSignal(worldPosition)) budgetTier = null;
            return;
        }
        budgetTier = obstruction(level, tier) == null ? tier : null;
        budgetPower = budgetTier == null ? 0 : upgrades.effects(SolarConfig.settings(), budgetTier.number()).boost(budgetTier.power());
    }

    private int saltAvailable() {
        var stack = salts.getStackInSlot(0);
        return charge + (stack.is(SalinityBlock.SALTS) ? stack.getCount() * CHARGE_PER_SALT : 0);
    }

    private int remainderAt(int divisor) {
        return treatmentDivisor == 0 ? 0 : (int) ((long) treatmentRemainder * divisor / treatmentDivisor);
    }

    private int remaining() {
        if (budgetTier == null) return 0;
        int available = Math.min(Math.min(water.getFluidAmount(), brine.getSpace()), saltAvailable());
        long supported = ((long) available * budgetPower - remainderAt(budgetPower)) / budgetTier.water();
        return (int) Math.max(0, Math.min(budgetPower - spent, supported));
    }

    private void delivered(int accepted) {
        if (accepted <= 0 || budgetTier == null) return;
        long treatment = remainderAt(budgetPower) + (long) accepted * budgetTier.water();
        int amount = (int) (treatment / budgetPower);
        treatmentRemainder = (int) (treatment % budgetPower);
        treatmentDivisor = budgetPower;
        if (amount > 0) {
            if (charge < amount) {
                salts.extractItem(0, 1, false);
                charge += CHARGE_PER_SALT;
            }
            water.consume(amount);
            brine.produce(amount);
            charge -= amount;
        }
        if (lastProduced != budgetTick) lastOutput = 0;
        lastProduced = budgetTick;
        lastOutput += accepted;
        setChanged();
    }

    private void pushEnergy(ServerLevel level) {
        int offer = remaining();
        if (offer == 0) return;
        var face = outputFace();
        var target = worldPosition.relative(face);
        if (!level.hasChunkAt(target)) return;
        if (energyConnection == null || connectedFace != face) {
            connectedFace = face;
            energyConnection = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, target, face.getOpposite());
        }
        var receiver = energyConnection.getCapability();
        if (receiver == null || !receiver.canReceive()) return;
        spent += offer;
        int accepted = 0;
        pushing = true;
        try {
            accepted = Math.clamp(receiver.receiveEnergy(offer, false), 0, offer);
        } finally {
            pushing = false;
            spent -= offer - accepted;
        }
        delivered(accepted);
    }

    private void pushBrine(ServerLevel level) {
        if (brine.isEmpty()) return;
        var face = brineFace();
        var target = worldPosition.relative(face);
        if (!level.hasChunkAt(target)) return;
        if (brineConnection == null || connectedBrineFace != face) {
            connectedBrineFace = face;
            brineConnection = BlockCapabilityCache.create(Capabilities.FluidHandler.BLOCK, level, target, face.getOpposite());
        }
        var receiver = brineConnection.getCapability();
        if (receiver == null) return;
        var action = IFluidHandler.FluidAction.SIMULATE;
        int fit = Math.clamp(receiver.fill(brine.getFluid().copy(), action), 0, brine.getFluidAmount());
        if (fit == 0) return;
        var offered = brine.drain(fit, IFluidHandler.FluidAction.EXECUTE);
        int accepted = 0;
        try {
            accepted = Math.clamp(receiver.fill(offered.copy(), IFluidHandler.FluidAction.EXECUTE), 0, offered.getAmount());
        } finally {
            brine.produce(offered.getAmount() - accepted);
        }
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, SalinityEntity dynamo) {
        if (level instanceof ServerLevel server) {
            dynamo.pushBrine(server);
            dynamo.prepare(server);
            dynamo.pushEnergy(server);
            dynamo.syncVisual(server);
        }
    }

    private void syncVisual(ServerLevel server) {
        int fill = displayStep(water.getFluidAmount(), CAPACITY);
        int waste = displayStep(brine.getFluidAmount(), CAPACITY);
        var tier = stage(server);
        int number = tier == null ? 0 : tier.number();
        int color = tier == null ? SalinityTiers.BASE_COLOR : tier.color();
        boolean sendLevels = fill != visualWater || waste != visualBrine
            || number != visualTier || color != visualColor;
        visualWater = fill;
        visualBrine = waste;
        visualTier = number;
        visualColor = color;
        var state = getBlockState();
        boolean active = !server.hasNeighborSignal(worldPosition) && production() > 0;
        if (state.getValue(TurbineBlock.ACTIVE) != active) {
            server.setBlock(worldPosition, state.setValue(TurbineBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
        } else if (sendLevels) {
            server.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    private static int displayStep(int amount, int maximum) {
        return Math.clamp((amount * DISPLAY_STEPS + maximum - 1) / maximum, 0, DISPLAY_STEPS);
    }

    static void clientTick(Level level, BlockPos pos, BlockState state, SalinityEntity dynamo) {
        dynamo.oldMovement = dynamo.movement;
        float target = state.getValue(TurbineBlock.ACTIVE) ? 1 : 0;
        dynamo.movement = Mth.lerp(.16F, dynamo.movement, target);
        if (dynamo.movement < .005F) dynamo.movement = 0;
        dynamo.oldRotation = dynamo.rotation;
        dynamo.rotation = (dynamo.rotation + (8 + 2 * dynamo.visualTier) * dynamo.movement) % 360;
    }

    float phase(float tick) {
        float advance = rotation - oldRotation;
        return oldRotation + (advance < 0 ? advance + 360 : advance) * tick;
    }

    float activity(float tick) { return Mth.lerp(tick, oldMovement, movement); }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Water", water.writeToNBT(registries, new CompoundTag()));
        tag.put("Brine", brine.writeToNBT(registries, new CompoundTag()));
        tag.put("Salts", salts.serializeNBT(registries));
        tag.put("Membrane", membrane.serializeNBT(registries));
        tag.putInt("Charge", charge);
        if (treatmentRemainder > 0) {
            tag.putInt("TreatmentRemainder", treatmentRemainder);
            tag.putInt("TreatmentDivisor", treatmentDivisor);
        }
        upgrades.save(tag, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        water.readFromNBT(registries, tag.getCompound("Water"));
        brine.readFromNBT(registries, tag.getCompound("Brine"));
        if (tag.contains("Salts")) salts.deserializeNBT(registries, tag.getCompound("Salts"));
        if (tag.contains("Membrane")) membrane.deserializeNBT(registries, tag.getCompound("Membrane"));
        charge = Math.clamp(tag.getInt("Charge"), 0, CHARGE_PER_SALT);
        treatmentDivisor = Math.max(0, tag.getInt("TreatmentDivisor"));
        treatmentRemainder = Math.clamp(tag.getInt("TreatmentRemainder"), 0, Math.max(0, treatmentDivisor - 1));
        upgrades.load(tag, registries);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putByte("Fill", (byte) displayStep(water.getFluidAmount(), CAPACITY));
        tag.putByte("Waste", (byte) displayStep(brine.getFluidAmount(), CAPACITY));
        var tier = level instanceof ServerLevel server ? stage(server) : null;
        tag.putByte("Tier", (byte) (tier == null ? 0 : tier.number()));
        tag.putInt("Tint", tier == null ? SalinityTiers.BASE_COLOR : tier.color());
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        visualWater = Math.clamp(tag.getByte("Fill"), 0, DISPLAY_STEPS);
        visualBrine = Math.clamp(tag.getByte("Waste"), 0, DISPLAY_STEPS);
        visualTier = Math.clamp(tag.getByte("Tier"), 0, SalinityTiers.LIMIT);
        visualColor = tag.getInt("Tint") & 0xFFFFFF;
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    enum Status { NO_WATER, NO_SALT, DISCONNECTED, RUNNING, REDSTONE, BRINE_FULL, INVALID_MEMBRANE, DISABLED, NO_DEMAND }

    private final class WaterTank extends FluidTank {
        private WaterTank() { super(CAPACITY, fluid -> fluid.is(Fluids.WATER)); }
        @Override protected void onContentsChanged() { setChanged(); }
        @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(FluidStack fluid, FluidAction action) { return FluidStack.EMPTY; }
        private void consume(int amount) { super.drain(amount, FluidAction.EXECUTE); }
    }

    private final class BrineTank extends FluidTank {
        private BrineTank() { super(CAPACITY, fluid -> fluid.is(ModContent.BRINE.get())); }
        @Override protected void onContentsChanged() { setChanged(); }
        @Override public int fill(FluidStack fluid, FluidAction action) { return 0; }
        private void produce(int amount) {
            if (amount > 0) super.fill(new FluidStack(ModContent.BRINE.get(), amount), FluidAction.EXECUTE);
        }
    }

    private final class SaltInlet implements IItemHandler {
        @Override public int getSlots() { return salts.getSlots(); }
        @Override public ItemStack getStackInSlot(int slot) { return salts.getStackInSlot(slot); }
        @Override public int getSlotLimit(int slot) { return salts.getSlotLimit(slot); }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return salts.isItemValid(slot, stack); }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return salts.insertItem(slot, stack, simulate); }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
    }

    private final class PowerOutput implements IEnergyStorage {
        @Override public int receiveEnergy(int amount, boolean simulate) { return 0; }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            if (amount <= 0 || pushing || !(level instanceof ServerLevel server) || isRemoved() || !server.getServer().isSameThread()) return 0;
            prepare(server);
            int taken = Math.min(amount, remaining());
            if (!simulate) {
                spent += taken;
                delivered(taken);
            }
            return taken;
        }

        @Override public int getEnergyStored() { return extractEnergy(Integer.MAX_VALUE, true); }
        @Override public int getMaxEnergyStored() {
            var tier = level instanceof ServerLevel server ? stage(server) : null;
            return tier == null ? 0 : upgrades.effects(SolarConfig.settings(), tier.number()).boost(tier.power());
        }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    }
}
