package fr.modpack.solarchimney;

import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

final class TurbineCooling {
    static final int TANK_CAPACITY = 8_000;
    static final int MAX_HEAT = 1_000;
    private static final int THROTTLE_AT = 600;
    private static final int DRY_HEAT_PER_TICK = 3;
    private static final int IDLE_COOLING_PER_TICK = 5;

    private final Runnable changed;
    private final FluidTank tank;
    private int heat;
    private int coolantRemainder;
    private Fluid remainderFluid = Fluids.EMPTY;
    private int pendingGeneration;
    private int pendingTier;

    TurbineCooling(Runnable changed, Predicate<FluidStack> coolantValidator) {
        this.changed = changed;
        tank = new MachineTank(() -> SolarConfig.machines().solar(), coolantValidator) {
            @Override
            protected void onContentsChanged() {
                changed.run();
            }
        };
    }

    IFluidHandler tank() {
        return tank;
    }

    FluidStack coolant() {
        return tank.getFluid();
    }

    int heat() {
        return heat;
    }

    // Only energy actually generated counts, including charging but excluding output reservations.
    void recordGeneration(int amount, int tier) {
        pendingGeneration += amount;
        pendingTier = tier;
        changed.run();
    }

    int tick(SolarConfig.Cooling config, Coolants coolants) {
        int generated = pendingGeneration;
        var definition = generated > 0 ? coolants.find(coolant(), pendingTier) : null;
        pendingGeneration = 0;
        int previousHeat = heat;
        int previousRemainder = coolantRemainder;
        var previousFluid = remainderFluid;
        if (!config.enabled()) {
            heat = 0;
            coolantRemainder = 0;
            remainderFluid = Fluids.EMPTY;
        } else if (generated == 0) {
            heat = Math.max(0, heat - IDLE_COOLING_PER_TICK);
        } else if (tank.isEmpty() || definition == null) {
            heat = Math.min(MAX_HEAT, heat + DRY_HEAT_PER_TICK);
        } else {
            if (remainderFluid != tank.getFluid().getFluid()) {
                remainderFluid = tank.getFluid().getFluid();
                coolantRemainder = 0;
            }
            int rate = definition.consumptionRate(config);
            long total = generated + (long) (coolantRemainder % rate);
            int needed = (int) (total / rate);
            coolantRemainder = (int) (total % rate);
            boolean cooled = needed == 0 || tank.drain(needed, IFluidHandler.FluidAction.EXECUTE).getAmount() == needed;
            heat = cooled ? Math.max(0, heat - definition.coolingPerTick()) : Math.min(MAX_HEAT, heat + DRY_HEAT_PER_TICK);
        }
        if (generated > 0 || heat != previousHeat || coolantRemainder != previousRemainder || remainderFluid != previousFluid) {
            changed.run();
        }
        return generated;
    }

    int productionPercent(SolarConfig.Cooling config) {
        if (!config.enabled() || heat <= THROTTLE_AT) {
            return 100;
        }
        return 100 - (100 - config.dryOutputPercent()) * (heat - THROTTLE_AT) / (MAX_HEAT - THROTTLE_AT);
    }

    CompoundTag save(HolderLookup.Provider registries) {
        var saved = tank.writeToNBT(registries, new CompoundTag());
        if (heat > 0) {
            saved.putInt("Heat", heat);
        }
        if (pendingGeneration > 0) {
            saved.putInt("PendingGeneration", pendingGeneration);
            saved.putInt("PendingTier", pendingTier);
        }
        if (coolantRemainder > 0) {
            saved.putInt("CoolantRemainder", coolantRemainder);
            saved.putString("RemainderFluid", BuiltInRegistries.FLUID.getKey(remainderFluid).toString());
        }
        return saved;
    }

    void load(HolderLookup.Provider registries, CompoundTag saved) {
        tank.readFromNBT(registries, saved);
        heat = Math.clamp(saved.getInt("Heat"), 0, MAX_HEAT);
        pendingGeneration = Math.max(0, saved.getInt("PendingGeneration"));
        pendingTier = Math.clamp(saved.getInt("PendingTier"), 1, SolarConfig.SHAFT_LIMIT + 1);
        var retainedFluid = ResourceLocation.tryParse(saved.getString("RemainderFluid"));
        if (retainedFluid != null && saved.contains("RemainderFluid")) {
            coolantRemainder = Math.max(0, saved.getInt("CoolantRemainder"));
            remainderFluid = BuiltInRegistries.FLUID.get(retainedFluid);
        } else {
            coolantRemainder = Math.max(0, saved.getInt("WaterRemainder"));
            remainderFluid = coolantRemainder > 0 ? Fluids.WATER : Fluids.EMPTY;
        }
    }
}
