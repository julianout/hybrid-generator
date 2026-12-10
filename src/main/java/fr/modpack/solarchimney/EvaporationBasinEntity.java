package fr.modpack.solarchimney;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

final class EvaporationBasinEntity extends BlockEntity {
    static final int CAPACITY = 4_000;
    static final int PER_CRYSTAL = 2_000;
    static final int RATE = 10;
    private static final TagKey<Fluid> INPUTS = TagKey.create(Registries.FLUID, SolarChimney.id("evaporation_inputs"));

    private final FluidTank tank = new FluidTank(CAPACITY, stack -> stack.is(INPUTS)) {
        @Override protected void onContentsChanged() { setChanged(); }
    };
    private final ItemStackHandler output = new ItemStackHandler(1) {
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };
    private final IItemHandler outlet = new ItemPort(output, false);
    private final IFluidHandler inlet = new IFluidHandler() {
        @Override public int getTanks() { return tank.getTanks(); }
        @Override public FluidStack getFluidInTank(int index) { return tank.getFluidInTank(index); }
        @Override public int getTankCapacity(int index) { return CAPACITY; }
        @Override public boolean isFluidValid(int index, FluidStack stack) { return tank.isFluidValid(index, stack); }
        @Override public int fill(FluidStack stack, FluidAction action) { return tank.fill(stack, action); }
        @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(FluidStack stack, FluidAction action) { return FluidStack.EMPTY; }
    };
    private int progress;

    EvaporationBasinEntity(BlockPos pos, BlockState state) { super(ModContent.EVAPORATION_ENTITY.get(), pos, state); }

    FluidTank tank() { return tank; }
    IFluidHandler inlet() { return inlet; }
    IItemHandler outlet() { return outlet; }
    ItemStackHandler output() { return output; }
    int progress() { return progress; }

    State state() {
        if (!(level instanceof ServerLevel server)) return State.DRY;
        if (output.getStackInSlot(0).getCount() >= output.getSlotLimit(0)) return State.FULL;
        if (tank.isEmpty()) return State.DRY;
        var vent = worldPosition.above();
        var cover = server.getBlockState(vent);
        if (!cover.getFluidState().isEmpty() || !cover.getCollisionShape(server, vent).isEmpty()
            || !server.dimensionType().hasSkyLight() || !server.canSeeSky(vent)) return State.COVERED;
        if (!server.isDay() || server.isRainingAt(vent)) return State.NO_SUN;
        return State.EVAPORATING;
    }

    Component description() {
        return state().label().append(" · ").append(Component.translatable("message.solar_chimney.basin.amounts",
            tank.getFluidAmount(), 100 * progress / PER_CRYSTAL));
    }

    static void tick(Level level, BlockPos pos, BlockState state, EvaporationBasinEntity basin) {
        if (!(level instanceof ServerLevel server)) return;
        if (basin.tank.getSpace() > 0 && Math.floorMod(server.getGameTime() + pos.asLong(), 20) == 0) basin.collectSeaWater(server);
        boolean evaporating = basin.state() == State.EVAPORATING;
        if (evaporating) basin.evaporate();
        var newState = state.setValue(TurbineBlock.ACTIVE, evaporating)
            .setValue(EvaporationBasinBlock.WET, !basin.tank.isEmpty())
            .setValue(EvaporationBasinBlock.HAS_CRYSTALS, !basin.output.getStackInSlot(0).isEmpty());
        if (newState != state) level.setBlock(pos, newState, Block.UPDATE_CLIENTS);
    }

    private void collectSeaWater(ServerLevel level) {
        for (var side : Direction.Plane.HORIZONTAL) {
            var neighbor = worldPosition.relative(side);
            if (!level.hasChunkAt(neighbor)) continue;
            var fluid = level.getFluidState(neighbor);
            if (fluid.is(Fluids.WATER) && fluid.isSource() && level.getBiome(neighbor).is(BiomeTags.IS_OCEAN)) {
                tank.fill(new FluidStack(ModContent.BRINE.get(), 250), IFluidHandler.FluidAction.EXECUTE);
                return;
            }
        }
    }

    private void evaporate() {
        int requested = Math.min(RATE, PER_CRYSTAL - progress);
        progress += tank.drain(requested, IFluidHandler.FluidAction.EXECUTE).getAmount();
        if (progress >= PER_CRYSTAL) {
            output.insertItem(0, new ItemStack(ModContent.BRINE_SALT.get()), false);
            progress -= PER_CRYSTAL;
        }
        setChanged();
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Water", tank.writeToNBT(registries, new CompoundTag()));
        tag.put("Crystals", output.serializeNBT(registries));
        tag.putInt("Progress", progress);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tank.readFromNBT(registries, tag.getCompound("Water"));
        if (tag.contains("Crystals")) output.deserializeNBT(registries, tag.getCompound("Crystals"));
        progress = Math.clamp(tag.getInt("Progress"), 0, PER_CRYSTAL - 1);
    }

    enum State {
        DRY, NO_SUN, COVERED, FULL, EVAPORATING;

        static final State[] VALUES = values();

        MutableComponent label() {
            return Component.translatable("message.solar_chimney.basin." + name().toLowerCase(Locale.ROOT));
        }
    }
}
