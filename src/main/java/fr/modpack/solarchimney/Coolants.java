package fr.modpack.solarchimney;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

record Coolants(List<Coolants.Definition> entries) {
    static Coolants load(ResourceManager resources) {
        return new Coolants(SolarData.loadFiles(resources, "solar_coolants", Definition.CODEC, id -> true).entrySet().stream()
            .filter(entry -> entry.getValue().enabled())
            .sorted(Map.Entry.<ResourceLocation, Definition>comparingByValue(Comparator.comparingInt(Definition::priority))
                .reversed().thenComparing(Map.Entry.comparingByKey()))
            .map(Map.Entry::getValue)
            .toList());
    }

    @Nullable
    Definition find(FluidStack fluid, int tier) {
        if (!fluid.isEmpty()) {
            for (var entry : entries) {
                if (tier >= entry.minTier() && tier <= entry.maxTier() && fluid.is(entry.fluids())) {
                    return entry;
                }
            }
        }
        return null;
    }

    int color(FluidStack fluid, int tier) {
        var active = find(fluid, tier);
        if (active != null) {
            return active.color();
        }
        if (!fluid.isEmpty()) {
            for (var entry : entries) {
                if (fluid.is(entry.fluids())) {
                    return entry.color();
                }
            }
        }
        return -1;
    }

    record Definition(TagKey<Fluid> fluids, int minTier, int maxTier, int fePerMillibucket, int coolingPerTick,
                      int color, int priority, boolean enabled) {
        private static final Codec<Integer> TIER = Codec.intRange(1, SolarConfig.SHAFT_LIMIT + 1);
        private static final Codec<Definition> CODEC = RecordCodecBuilder.<Definition>create(instance -> instance.group(
            TagKey.codec(Registries.FLUID).fieldOf("fluid_tag").forGetter(Definition::fluids),
            TIER.optionalFieldOf("minimum_tier", 1).forGetter(Definition::minTier),
            TIER.optionalFieldOf("maximum_tier", SolarConfig.SHAFT_LIMIT + 1).forGetter(Definition::maxTier),
            Codec.intRange(1, Integer.MAX_VALUE).optionalFieldOf("fe_per_millibucket", 0).forGetter(Definition::fePerMillibucket),
            Codec.intRange(1, TurbineCooling.MAX_HEAT).optionalFieldOf("cooling_per_tick", 10).forGetter(Definition::coolingPerTick),
            SolarData.COLOR.optionalFieldOf("color", -1).forGetter(Definition::color),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(Definition::priority),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Definition::enabled)
        ).apply(instance, Definition::new)).validate(entry -> entry.minTier() <= entry.maxTier()
            ? DataResult.success(entry) : DataResult.error(() -> "minimum_tier must be at most maximum_tier"));

        int consumptionRate(SolarConfig.Cooling config) {
            return fePerMillibucket > 0 ? fePerMillibucket : config.fePerMillibucket();
        }
    }
}
