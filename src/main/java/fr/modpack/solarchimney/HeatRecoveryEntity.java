package fr.modpack.solarchimney;

import java.math.BigInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

final class HeatRecoveryEntity extends BlockEntity {
    static final int CAPACITY = 2_000;
    private final GeneratorUpgrades upgrades = new GeneratorUpgrades(GeneratorUpgrades.Support.PRODUCTION, this::tier, this::setChanged);
    private final FluidTank coolant = new CoolantTank();
    private final ItemStackHandler module = new ItemStackHandler(1) {
        @Override public int getSlotLimit(int slot) { return 1; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(HeatRecoveryBlock.MODULES) && level instanceof ServerLevel server && tiers(server).forModule(stack) != null;
        }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    private final IEnergyStorage output = new PowerOutput();
    @Nullable private BlockCapabilityCache<IEnergyStorage, Direction> connection;
    @Nullable private Direction connectedFace;
    @Nullable private ResourceManager loadedResources;
    @Nullable private HeatRecoveryTiers definitions;
    @Nullable private HeatRecoveryTiers.Tier budgetTier;
    @Nullable private HeatRecoveryTiers.Coolant tickCoolant;
    private long budgetTick = Long.MIN_VALUE;
    private int base;
    private int bonusCap;
    private int spent;
    // Fraction of a millibucket already used. Card changes can introduce coprime
    // bonus caps, so the exact denominator can exceed a long in custom packs.
    private BigInteger remainder = BigInteger.ZERO;
    private BigInteger divisor = BigInteger.ONE;
    private int completed;
    private boolean pushing;
    private State state = State.NO_SOURCE;
    private int visualColor = HeatRecoveryTiers.DEFAULT_COLOR;

    HeatRecoveryEntity(BlockPos pos, BlockState block) { super(ModContent.HEAT_ENTITY.get(), pos, block); }

    Direction outputFace() { return getBlockState().getValue(TurbineBlock.FACING); }
    GeneratorUpgrades upgrades() { return upgrades; }
    FluidTank coolant() { return coolant; }
    ItemStackHandler module() { return module; }
    IEnergyStorage output() { return output; }

    int tier() {
        var tier = tierData();
        return tier == null ? 0 : tier.number();
    }

    int color() {
        var tier = tierData();
        return tier == null ? HeatRecoveryTiers.DEFAULT_COLOR : tier.color();
    }

    int visualColor() { return visualColor; }

    boolean hasModuleSlot() {
        return !module.getStackInSlot(0).isEmpty()
            || level instanceof ServerLevel server && tiers(server).tiers().size() > 1;
    }

    boolean hasCoolant() {
        var tier = tierData();
        return !coolant.isEmpty() || tier != null && tier.coolant().isPresent();
    }

    Fluid coolantFluid() {
        if (!coolant.isEmpty()) return coolant.getFluid().getFluid();
        var tier = tierData();
        return tier == null ? Fluids.EMPTY : tier.coolant().map(HeatRecoveryTiers.Coolant::fluid)
            .flatMap(BuiltInRegistries.FLUID::getOptional).orElse(Fluids.EMPTY);
    }

    int potential() {
        if (level instanceof ServerLevel server && server.getServer().isSameThread()) prepare(server);
        return state == State.NO_DEMAND ? spent + remaining() : 0;
    }

    record Reading(int production, int potential, State state) {}

    Reading reading() {
        int available = potential();
        int produced = production();
        return new Reading(produced, available, state == State.NO_DEMAND && produced > 0 ? State.RUNNING : state);
    }

    int production() {
        if (level == null) return 0;
        long age = level.getGameTime() - budgetTick;
        if (age == 0) return spent > 0 && !pushing ? spent : completed;
        return age == 1 ? spent : 0;
    }

    State status() {
        return reading().state();
    }

    private boolean accepts(FluidStack fluid) {
        var tier = tierData();
        return tier != null && tier.coolant().isPresent()
            && BuiltInRegistries.FLUID.getKey(fluid.getFluid()).equals(tier.coolant().orElseThrow().fluid());
    }

    private HeatRecoveryTiers tiers(ServerLevel server) {
        var resources = server.getServer().getResourceManager();
        if (resources != loadedResources || definitions == null) {
            loadedResources = resources;
            definitions = SolarData.forResources(resources).heatRecoveryTiers();
        }
        return definitions;
    }

    @Nullable HeatRecoveryTiers configuredTiers() {
        return level instanceof ServerLevel server ? tiers(server) : null;
    }

    @Nullable HeatRecoveryTiers.Tier tierData() {
        if (!(level instanceof ServerLevel server)) return null;
        var installed = module.getStackInSlot(0);
        return installed.isEmpty() || installed.is(HeatRecoveryBlock.MODULES) ? tiers(server).forModule(installed) : null;
    }

    private State condition(ServerLevel server, @Nullable HeatRecoveryTiers.Tier tier) {
        if (tier == null) return tiers(server).tiers().isEmpty() ? State.DISABLED : State.INVALID_MODULE;
        if (server.hasNeighborSignal(worldPosition)) return State.REDSTONE;
        var hotPos = worldPosition.relative(outputFace().getOpposite());
        if (!server.hasChunkAt(hotPos)) return State.NO_SOURCE;
        var hot = server.getBlockState(hotPos);
        if (!hot.is(tier.heatSources())) return State.NO_SOURCE;
        if (!tier.isHot(hot)) return State.SOURCE_IDLE;
        var vent = worldPosition.above();
        var top = server.getBlockState(vent);
        if (!top.getFluidState().isEmpty() || !top.getCollisionShape(server, vent).isEmpty()) return State.VENT_BLOCKED;
        return State.NO_DEMAND;
    }

    private void prepare(ServerLevel server) {
        long now = server.getGameTime();
        if (budgetTick != now) {
            completed = budgetTick == now - 1 ? spent : 0;
            budgetTick = now;
            spent = 0;
        }
        if (pushing) return;
        var tier = tierData();
        state = condition(server, tier);
        if (spent != 0) {
            if (tier != budgetTier) base = bonusCap = 0;
            return;
        }
        budgetTier = tier;
        base = bonusCap = 0;
        tickCoolant = null;
        if (tier == null || state != State.NO_DEMAND) return;

        var cards = upgrades.effects(SolarConfig.settings(), tier.number());
        base = cards.boost(tier.power());
        var profile = tier.coolant().orElse(null);
        if (profile != null) {
            bonusCap = cards.boost(tier.power() + profile.boost()) - base;
            tickCoolant = profile;
        }
    }

    private void consumeBonus(int before, int accepted) {
        int addedBonus = Math.max(0, before + accepted - base) - Math.max(0, before - base);
        if (addedBonus <= 0 || tickCoolant == null || bonusCap <= 0) return;
        long usage = (long) addedBonus * tickCoolant.amount();
        int amount = (int) (usage / bonusCap);
        // Full-load transfers cost an integer amount and leave any prior debt unchanged.
        if (usage % bonusCap != 0) {
            var cap = BigInteger.valueOf(bonusCap);
            var sum = remainder.multiply(cap).add(divisor.multiply(BigInteger.valueOf(usage % bonusCap)));
            var denominator = divisor.multiply(cap);
            if (sum.compareTo(denominator) >= 0) {
                amount++;
                sum = sum.subtract(denominator);
            }
            var gcd = sum.gcd(denominator);
            remainder = sum.divide(gcd);
            divisor = denominator.divide(gcd);
        }
        // A successful drain already marks the block entity dirty via CoolantTank.
        if (amount == 0 || coolant.drain(amount, FluidTank.FluidAction.EXECUTE).isEmpty()) setChanged();
    }

    private int remaining() {
        if (state != State.NO_DEMAND) return 0;
        int extra = 0;
        if (bonusCap > 0 && tickCoolant != null && !coolant.isEmpty() && accepts(coolant.getFluid())) {
            int alreadyUsed = Math.max(0, spent - base);
            int available = coolant.getFluidAmount();
            int cost = tickCoolant.amount();
            extra = Math.max(0, bonusCap - alreadyUsed);
            if (available <= cost) {
                // Floor only the final FE offer. Never round the saved mB debt to the new cap.
                int supported = remainder.signum() == 0 ? (int) ((long) available * bonusCap / cost)
                    : divisor.multiply(BigInteger.valueOf(available)).subtract(remainder)
                        .multiply(BigInteger.valueOf(bonusCap)).divide(divisor.multiply(BigInteger.valueOf(cost))).intValueExact();
                extra = Math.min(extra, supported);
            }
        }
        return Math.max(0, base - spent) + extra;
    }

    static void tick(Level level, BlockPos pos, BlockState block, HeatRecoveryEntity recovery) {
        if (!(level instanceof ServerLevel server)) return;
        recovery.prepare(server);
        recovery.push(server);
        boolean active = recovery.production() > 0;
        int color = recovery.color();
        boolean colorChanged = recovery.visualColor != color;
        recovery.visualColor = color;
        if (recovery.getBlockState().getValue(TurbineBlock.ACTIVE) != active) {
            level.setBlock(pos, recovery.getBlockState().setValue(TurbineBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
        } else if (colorChanged) {
            server.sendBlockUpdated(pos, block, block, Block.UPDATE_CLIENTS);
        }
    }

    private void push(ServerLevel server) {
        int offer = remaining();
        if (offer == 0) return;
        var face = outputFace();
        var target = worldPosition.relative(face);
        if (!server.hasChunkAt(target)) return;
        if (connection == null || connectedFace != face) {
            connectedFace = face;
            connection = BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, server, target, face.getOpposite());
        }
        var receiver = connection.getCapability();
        if (receiver == null || !receiver.canReceive()) return;
        int before = spent;
        spent += offer;
        pushing = true;
        int accepted = 0;
        try {
            accepted = Math.clamp(receiver.receiveEnergy(offer, false), 0, offer);
        } finally {
            pushing = false;
            spent = before + accepted;
        }
        consumeBonus(before, accepted);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Module", module.serializeNBT(registries));
        tag.put("Coolant", coolant.writeToNBT(registries, new CompoundTag()));
        if (remainder.signum() != 0) {
            if (divisor.bitLength() <= 31) {
                tag.putInt("CoolantRemainder", remainder.intValueExact());
                tag.putInt("CoolantDivisor", divisor.intValueExact());
            } else {
                tag.putByteArray("CoolantRemainder", remainder.toByteArray());
                tag.putByteArray("CoolantDivisor", divisor.toByteArray());
            }
        }
        upgrades.save(tag, registries);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Module")) module.deserializeNBT(registries, tag.getCompound("Module"));
        coolant.readFromNBT(registries, tag.getCompound("Coolant"));
        divisor = readFractionPart(tag, "CoolantDivisor").max(BigInteger.ONE);
        remainder = readFractionPart(tag, "CoolantRemainder").max(BigInteger.ZERO).min(divisor.subtract(BigInteger.ONE));
        upgrades.load(tag, registries);
    }

    private static BigInteger readFractionPart(CompoundTag tag, String key) {
        return tag.contains(key, Tag.TAG_BYTE_ARRAY) ? new BigInteger(1, tag.getByteArray(key)) : BigInteger.valueOf(tag.getInt(key));
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putInt("Tint", color());
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        int tint = tag.contains("Tint") ? tag.getInt("Tint") & 0xFFFFFF : HeatRecoveryTiers.DEFAULT_COLOR;
        if (tint == visualColor) return;
        visualColor = tint;
        if (level != null && level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    enum State {
        NO_SOURCE, SOURCE_IDLE, VENT_BLOCKED, REDSTONE, NO_DEMAND, RUNNING, DISABLED, INVALID_MODULE;

        static final State[] VALUES = values();
    }

    private final class CoolantTank extends MachineTank {
        private CoolantTank() { super(() -> SolarConfig.machines().heat(), HeatRecoveryEntity.this::accepts); }

        @Override protected void onContentsChanged() { setChanged(); }

        @Override public FluidStack drain(int amount, FluidAction action) {
            return pushing ? FluidStack.EMPTY : super.drain(amount, action);
        }

        @Override public FluidStack drain(FluidStack stack, FluidAction action) {
            return pushing ? FluidStack.EMPTY : super.drain(stack, action);
        }
    }

    private final class PowerOutput implements IEnergyStorage {
        @Override public int receiveEnergy(int amount, boolean simulate) { return 0; }

        @Override public int extractEnergy(int amount, boolean simulate) {
            if (amount <= 0 || pushing || isRemoved() || !(level instanceof ServerLevel server)
                || !server.getServer().isSameThread()) return 0;
            prepare(server);
            int taken = Math.min(amount, remaining());
            if (!simulate && taken > 0) {
                int before = spent;
                spent += taken;
                consumeBonus(before, taken);
            }
            return taken;
        }

        @Override public int getEnergyStored() { return extractEnergy(Integer.MAX_VALUE, true); }
        @Override public int getMaxEnergyStored() { return potential(); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    }
}
