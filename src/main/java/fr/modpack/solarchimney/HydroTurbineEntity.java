package fr.modpack.solarchimney;

import it.unimi.dsi.fastutil.HashCommon;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

final class HydroTurbineEntity extends BlockEntity {
    private static final int CHECK_INTERVAL = 10;
    private final IEnergyStorage output = new PowerOutput();
    private final GeneratorUpgrades upgrades = new GeneratorUpgrades(GeneratorUpgrades.Support.PRODUCTION, this::tier, this::setChanged);
    private final int checkPhase;
    private HydroStructure.Plan plan = new HydroStructure.Plan(0, List.of());
    @Nullable private ResourceManager checkedResources;
    @Nullable private HydroTiers cachedTiers;
    @Nullable private Direction checkedFacing;
    @Nullable private Direction connectedFace;
    @Nullable private BlockCapabilityCache<IEnergyStorage, Direction> connection;
    private long checkedAt = Long.MIN_VALUE;
    private long checkAgain;
    private long budgetTick = Long.MIN_VALUE;
    private int waterPaid;
    @Nullable private HydroIntakeEntity intake;
    private int waterRate;
    private int spent;
    private int delivered;
    private int previousDelivery;
    private int tier;
    private int color = HydroTiers.DEFAULT_COLOR;
    private int[] rotorColors = new int[0];
    private int power;
    private HydroStructure.Flow flow = HydroStructure.Flow.INCOMPLETE;
    private final float[] oldAngles = new float[HydroTiers.LIMIT];
    private final float[] angles = new float[HydroTiers.LIMIT];
    private final float[] speeds = new float[HydroTiers.LIMIT];
    static final float FALL_PER_TICK = .62F;
    static final int OUTLET_TICKS = 4;
    // One bit per intake tick, most recent first. T12 needs 44 bits including outlet and interpolation.
    private long waterHistory;
    private boolean detailed = true;
    private HydroStructure.Discharge discharge = HydroStructure.Discharge.CONFINED;

    HydroTurbineEntity(BlockPos pos, BlockState state) {
        super(ModContent.HYDRO_ENTITY.get(), pos, state);
        checkPhase = Math.floorMod(HashCommon.murmurHash3(pos.asLong()), CHECK_INTERVAL);
    }

    Direction facing() { return getBlockState().getValue(TurbineBlock.FACING); }
    Direction outputFace() { return facing().getOpposite(); }
    IEnergyStorage energy() { return output; }
    GeneratorUpgrades upgrades() { return upgrades; }
    int tier() { return tier; }
    int color() { return color; }
    int rotorColor(int stage) { return stage <= rotorColors.length ? rotorColors[stage - 1] : color; }
    int power() { return power; }
    net.minecraft.world.level.material.Fluid fluid() {
        return intake == null || intake.isRemoved() ? net.minecraft.world.level.material.Fluids.EMPTY : intake.fluid();
    }
    int waterAmount() { return intake == null || intake.isRemoved() ? 0 : intake.amount(); }
    int waterRate() { return waterRate; }
    int production() {
        if (level == null) return 0;
        long now = level.getGameTime();
        if (budgetTick == now) return delivered > 0 ? delivered : previousDelivery;
        return budgetTick == now - 1 ? delivered : 0;
    }
    HydroStructure.Flow flow() { return flow; }

    void invalidateStructure() { checkedAt = Long.MIN_VALUE; }

    boolean usesPart(BlockPos pos) {
        if (level instanceof ServerLevel server) {
            prepare(server);
            if (tier > 0 && pos.equals(worldPosition.above(HydroTiers.head(tier)))
                && server.getBlockEntity(pos) instanceof HydroIntakeEntity) return true;
            for (var section : plan.chunks()) {
                if (section.pos().x != (pos.getX() >> 4) || section.pos().z != (pos.getZ() >> 4)) continue;
                for (var cell : section.cells()) {
                    if (cell.tier() > tier + 1) break;
                    if (cell.pos().equals(pos) && server.getBlockState(pos).is(cell.block())) return true;
                }
            }
            return false;
        }
        // On the client the server decides which plan the part belongs to.
        return pos.getY() - worldPosition.getY() <= HydroTiers.head(Math.max(1, tier + 1));
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, HydroTurbineEntity turbine) {
        if (level instanceof ServerLevel server) {
            turbine.prepare(server);
            if (turbine.power > 0 && turbine.payWater()) turbine.push(server);
        }
    }

    static void clientTick(Level level, BlockPos pos, BlockState state, HydroTurbineEntity turbine) {
        if (turbine.tier == 0) return;
        boolean active = state.getValue(TurbineBlock.ACTIVE);
        int head = HydroTiers.head(turbine.tier);
        int fallTicks = Mth.ceil((head - 1) / FALL_PER_TICK);
        int duration = fallTicks + OUTLET_TICKS;
        turbine.waterHistory = ((turbine.waterHistory << 1) | (active ? 1L : 0L)) & ((1L << (duration + 1)) - 1);
        float fullSpeed = turbine.fullSpeed();
        for (int stage = 1; stage <= turbine.tier; stage++) {
            int index = stage - 1;
            float depth = head - HydroTiers.head(stage) + .5F;
            boolean wet = (turbine.waterHistory & (1L << (Mth.ceil(depth / FALL_PER_TICK) - 1))) != 0;
            float next = Mth.lerp(wet ? .17F : .095F, turbine.speeds[index], wet ? fullSpeed : 0);
            turbine.speeds[index] = next < .04F ? 0 : next;
            turbine.oldAngles[index] = turbine.angles[index];
            turbine.angles[index] = (turbine.angles[index] + turbine.speeds[index]) % 360F;
        }
        if ((turbine.waterHistory >>> (fallTicks - 1)) == 0) return;
        turbine.discharge = HydroStructure.discharge(level, pos, turbine.facing());
        if ((turbine.waterHistory & (1L << (duration - 1))) != 0 && level.random.nextFloat() < .62F) {
            var face = turbine.facing();
            var sideways = face.getClockWise();
            var exit = pos.above().relative(face, HydroStructure.OUTLET_LENGTH);
            boolean falls = turbine.discharge == HydroStructure.Discharge.DROP;
            boolean confined = turbine.discharge == HydroStructure.Discharge.CONFINED;
            float spray = .19F * (level.random.nextFloat() - .5F);
            for (int i = 0; i < (falls ? 4 : 2); i++) {
                double scatter = (level.random.nextDouble() - .5) * (falls ? .48 : .36);
                double along = (confined ? .37 : 1.13) + .18 * level.random.nextDouble();
                level.addParticle(ParticleTypes.SPLASH, exit.getX() + .5 + sideways.getStepX() * scatter + face.getStepX() * along,
                    exit.getY() + (falls ? -.64 : .20) + level.random.nextDouble() * .17,
                    exit.getZ() + .5 + sideways.getStepZ() * scatter + face.getStepZ() * along,
                    face.getStepX() * .09 + sideways.getStepX() * spray, .09 + level.random.nextDouble() * .15,
                    face.getStepZ() * .09 + sideways.getStepZ() * spray);
            }
        }
    }

    float angle(int stage, float partialTick) {
        int index = stage - 1;
        float change = angles[index] - oldAngles[index];
        if (change < 0) change += 360;
        return oldAngles[index] + change * partialTick;
    }

    private float fullSpeed() { return Math.min(11, 5.4F + tier * .85F); }
    float load(int stage) { return Mth.clamp(speeds[stage - 1] / fullSpeed(), 0, 1); }
    long waterHistory() { return waterHistory; }
    boolean detailed(double distanceSqr) {
        return detailed = distanceSqr < (detailed ? 26 * 26 : 22 * 22);
    }
    HydroStructure.Discharge discharge() { return discharge; }

    private void prepare(ServerLevel level) {
        long now = level.getGameTime();
        boolean newTick = budgetTick != now;
        if (newTick) {
            previousDelivery = budgetTick == now - 1 ? delivered : 0;
            budgetTick = now;
            waterPaid = 0;
            spent = 0;
            delivered = 0;
        }
        var face = facing();
        var resources = level.getServer().getResourceManager();
        // Datapack reloads replace the manager; don't let the scheduled scan keep old tiers live.
        boolean checkStructure = checkedResources != resources || checkedFacing != face
            || now < checkedAt || now >= checkAgain || checkedAt == Long.MIN_VALUE;
        boolean definitionsChanged = false;
        if (checkStructure) {
            var tiers = SolarData.forResources(resources).hydroTiers();
            definitionsChanged = tiers != cachedTiers;
            if (checkedFacing != face || definitionsChanged) {
                plan = HydroStructure.plan(worldPosition, face, tiers);
                cachedTiers = tiers;
                checkedFacing = face;
            }
            checkedResources = resources;
            checkedAt = now;
            checkAgain = now + Math.floorMod(checkPhase - Math.floorMod(now, CHECK_INTERVAL) - 1, CHECK_INTERVAL) + 1;
        }
        var result = HydroStructure.inspect(level, worldPosition, plan);
        int formed = result.tier();
        var stage = formed == 0 ? null : cachedTiers.get(formed);
        intake = formed != 0 && level.getBlockEntity(worldPosition.above(HydroTiers.head(formed))) instanceof HydroIntakeEntity found
            && !found.isRemoved() ? found : null;
        waterRate = stage == null ? 0 : stage.water();
        var previousFlow = flow;
        flow = result.flow();
        if (stage != null) {
            if (level.hasNeighborSignal(worldPosition)) flow = HydroStructure.Flow.REDSTONE;
            else if (intake == null) flow = HydroStructure.Flow.NO_SOURCE;
            else if (flow == HydroStructure.Flow.RUNNING && (intake.amount() + waterPaid < waterRate || (waterPaid < waterRate && !intake.usable()))) {
                flow = HydroStructure.Flow.NO_WATER;
            }
        }
        boolean active = flow == HydroStructure.Flow.RUNNING;
        power = active ? upgrades.effects(SolarConfig.settings(), formed).boost(stage.power()) : 0;
        if (!newTick && !checkStructure && tier == formed && previousFlow == flow) return;
        int tint = stage == null ? HydroTiers.DEFAULT_COLOR : stage.color();
        var state = getBlockState();
        if (tier != formed || definitionsChanged || state.getValue(TurbineBlock.ACTIVE) != active) {
            if (tier != formed || definitionsChanged) {
                rotorColors = cachedTiers.stages().subList(0, formed).stream().mapToInt(HydroTiers.Stage::color).toArray();
            }
            tier = formed;
            color = tint;
            if (state.getValue(TurbineBlock.ACTIVE) != active) {
                level.setBlock(worldPosition, state.setValue(TurbineBlock.ACTIVE, active), Block.UPDATE_CLIENTS);
            } else {
                level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
            }
        }
    }

    private int remaining() { return Math.max(0, power - spent); }

    private boolean payWater() {
        if (intake == null || intake.isRemoved()) return false;
        if (waterPaid >= waterRate) return true;
        if (!intake.consume(waterRate - waterPaid)) return false;
        waterPaid = waterRate;
        return true;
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
        spent += offer;
        int accepted = 0;
        try {
            accepted = Math.clamp(receiver.receiveEnergy(offer, false), 0, offer);
        } finally {
            spent -= offer - accepted;
        }
        delivered += accepted;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        upgrades.save(tag, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        upgrades.load(tag, registries);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putInt("Tier", tier);
        tag.putInt("Color", color);
        tag.putIntArray("RotorColors", rotorColors);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        int updatedTier = Math.clamp(tag.getInt("Tier"), 0, HydroTiers.LIMIT);
        if (tier != updatedTier) {
            waterHistory = 0;
            for (int i = updatedTier; i < tier; i++) {
                speeds[i] = oldAngles[i] = angles[i] = 0;
            }
        }
        tier = updatedTier;
        for (int i = 0; i < tier; i++) speeds[i] = Math.min(speeds[i], fullSpeed());
        color = tag.getInt("Color") & 0xFFFFFF;
        var colors = tag.getIntArray("RotorColors");
        rotorColors = colors.length == tier ? colors : new int[0];
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    private final class PowerOutput implements IEnergyStorage {
        @Override public int receiveEnergy(int amount, boolean simulate) { return 0; }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            if (amount <= 0 || !(level instanceof ServerLevel server) || isRemoved() || !server.getServer().isSameThread()) return 0;
            prepare(server);
            int taken = Math.min(amount, remaining());
            if (!simulate && taken > 0) {
                if (!payWater()) return 0;
                spent += taken;
                delivered += taken;
            }
            return taken;
        }

        @Override public int getEnergyStored() { return extractEnergy(Integer.MAX_VALUE, true); }
        @Override public int getMaxEnergyStored() { return power; }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    }
}
