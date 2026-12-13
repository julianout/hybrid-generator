package fr.modpack.solarchimney;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;


final class HydroIntakeEntity extends BlockEntity {
    static final int CAPACITY = 8_000;
    static final TagKey<Fluid> FLUIDS = TagKey.create(Registries.FLUID, SolarChimney.id("hydro_fluids"));
    boolean usable() { return !tank.isEmpty() && tank.isFluidValid(tank.getFluid()); }
    Fluid fluid() { return tank.getFluid().getFluid(); }
    private final IntakeTank tank = new IntakeTank();

    HydroIntakeEntity(BlockPos pos, BlockState state) {
        super(ModContent.HYDRO_INTAKE_ENTITY.get(), pos, state);
    }

    IFluidHandler inlet() { return tank; }
    int amount() { return tank.getFluidAmount(); }
    boolean consume(int amount) { return !isRemoved() && usable() && tank.consume(amount); }

    void copyWaterTo(ItemStack stack, HolderLookup.Provider registries) {
        var data = new CompoundTag();
        data.put("Water", tank.writeToNBT(registries, new CompoundTag()));
        BlockItem.setBlockEntityData(stack, getType(), data);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Water", tank.writeToNBT(registries, new CompoundTag()));
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tank.readFromNBT(registries, tag.getCompound("Water"));
    }

    private final class IntakeTank extends MachineTank {
        private IntakeTank() { super(() -> SolarConfig.machines().hydro(), stack -> stack.is(FLUIDS)); }

        @Override public int fill(FluidStack resource, FluidAction action) {
            return isRemoved() ? 0 : super.fill(resource, action);
        }

        @Override public FluidStack drain(int amount, FluidAction action) { return isRemoved() || usable() ? FluidStack.EMPTY : super.drain(amount, action); }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) { return isRemoved() || usable() ? FluidStack.EMPTY : super.drain(resource, action); }
        @Override protected void onContentsChanged() { setChanged(); }

        private boolean consume(int amount) {
            return amount > 0 && getFluidAmount() >= amount
                && super.drain(amount, FluidAction.EXECUTE).getAmount() == amount;
        }
    }
}
