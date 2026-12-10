package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

final class HydroIntakeEntity extends BlockEntity {
    static final int CAPACITY = 8_000;
    private final IntakeTank tank = new IntakeTank();

    HydroIntakeEntity(BlockPos pos, BlockState state) {
        super(ModContent.HYDRO_INTAKE_ENTITY.get(), pos, state);
    }

    IFluidHandler inlet() { return tank; }
    int amount() { return tank.getFluidAmount(); }
    boolean consume(int amount) { return !isRemoved() && tank.consume(amount); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Water", tank.writeToNBT(registries, new CompoundTag()));
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tank.readFromNBT(registries, tag.getCompound("Water"));
    }

    private final class IntakeTank extends FluidTank {
        private IntakeTank() { super(CAPACITY, stack -> stack.is(Fluids.WATER)); }

        @Override public int fill(FluidStack resource, FluidAction action) {
            return isRemoved() ? 0 : super.fill(resource, action);
        }

        @Override public FluidStack drain(int amount, FluidAction action) { return FluidStack.EMPTY; }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) { return FluidStack.EMPTY; }
        @Override protected void onContentsChanged() { setChanged(); }

        private boolean consume(int amount) {
            return amount > 0 && getFluidAmount() >= amount
                && super.drain(amount, FluidAction.EXECUTE).getAmount() == amount;
        }
    }
}
