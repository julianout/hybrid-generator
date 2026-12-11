package fr.modpack.solarchimney;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

record Fuels(List<Fuels.Entry> entries) {
    static Fuels load(ResourceManager resources) {
        var definitions = SolarData.loadFiles(resources, "solar_fuels", Definition.CODEC, id -> true);
        return new Fuels(definitions.entrySet().stream()
            .filter(entry -> entry.getValue().enabled())
            .sorted(Map.Entry.<ResourceLocation, Definition>comparingByValue(Comparator.comparingInt(Definition::priority))
                .reversed().thenComparing(Map.Entry.comparingByKey()))
            .map(entry -> entry.getValue().toEntry(entry.getKey()))
            .toList());
    }

    @Nullable Heat find(ItemStack stack) {
        if (!stack.isEmpty()) {
            for (var entry : entries) {
                if (stack.is(entry.items())) {
                    return entry.heat();
                }
            }
        }
        return null;
    }

    record Heat(int minimumTier, int duration, int output, int color, DustColorTransitionOptions particles) {
        static final MapCodec<Heat> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.intRange(1, SolarConfig.SHAFT_LIMIT + 1).fieldOf("minimum_tier").forGetter(Heat::minimumTier),
            Codec.intRange(1, 1_000_000).fieldOf("burn_ticks").forGetter(Heat::duration),
            Codec.intRange(1, 1_000_000).fieldOf("fe_per_tick").forGetter(Heat::output),
            SolarData.COLOR.optionalFieldOf("color", ShaftTiers.BASE_COLOR).forGetter(Heat::color)
        ).apply(instance, Heat::new));

        private Heat(int minimumTier, int duration, int output, int color) {
            this(minimumTier, duration, output, color, SolarData.heat(color));
        }
    }

    record Entry(ResourceLocation id, TagKey<Item> items, Heat heat) {}

    private record Definition(ResourceLocation itemTag, Heat heat, int priority, boolean enabled) {
        static final Codec<Definition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("item_tag").forGetter(Definition::itemTag),
            Heat.CODEC.forGetter(Definition::heat),
            Codec.INT.optionalFieldOf("priority", 0).forGetter(Definition::priority),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Definition::enabled)
        ).apply(instance, Definition::new));

        Entry toEntry(ResourceLocation id) {
            return new Entry(id, TagKey.create(Registries.ITEM, itemTag), heat);
        }
    }
}
