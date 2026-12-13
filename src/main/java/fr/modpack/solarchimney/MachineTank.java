package fr.modpack.solarchimney;

import java.util.function.IntSupplier;
import java.util.function.Predicate;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

// A smaller pack limit must not delete existing contents or produce negative fills.
class MachineTank extends FluidTank {
    private final IntSupplier limit;

    MachineTank(IntSupplier limit, Predicate<FluidStack> validator) {
        super(limit.getAsInt(), validator);
        this.limit = limit;
    }

    @Override public int getCapacity() { return limit.getAsInt(); }
    @Override public int getTankCapacity(int index) { return getCapacity(); }
    @Override public int getSpace() { return Math.max(0, getCapacity() - getFluidAmount()); }

    @Override public int fill(FluidStack resource, FluidAction action) {
        int max = getCapacity();
        if (getFluidAmount() >= max) return 0;
        setCapacity(max);
        return super.fill(resource, action);
    }
}