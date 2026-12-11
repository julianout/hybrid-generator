package fr.modpack.solarchimney;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

record SalinityTiers(List<Tier> tiers, Map<Item, Tier> membranes) {
    static final int LIMIT = 12;
    static final int BASE_COLOR = 0x7AD5E5;

    @Nullable Tier forMembrane(ItemStack stack) {
        if (tiers.isEmpty()) return null;
        return stack.isEmpty() ? tiers.getFirst() : membranes.get(stack.getItem());
    }

    static SalinityTiers load(ResourceManager resources) {
        var files = SolarData.loadFiles(resources, "brine_tiers", Definition.CODEC,
            id -> id.getNamespace().equals(SolarChimney.ID));
        var tiers = new ArrayList<Tier>();
        var membranes = new HashMap<Item, Tier>();
        for (int number = 1; number <= LIMIT; number++) {
            var definition = files.get(SolarChimney.id(Integer.toString(number)));
            if (definition == null || !definition.enabled()) break;
            Item membrane = definition.membrane().flatMap(BuiltInRegistries.ITEM::getOptional).orElse(Items.AIR);
            if (number == 1 ? definition.membrane().isPresent() : membrane == Items.AIR || membranes.containsKey(membrane)) {
                LogUtils.getLogger().warn("Invalid membrane for brine tier {}: {}", number, definition.membrane());
                break;
            }
            var tier = new Tier(number, definition.power(), definition.water(), definition.color());
            tiers.add(tier);
            if (membrane != Items.AIR) membranes.put(membrane, tier);
        }
        return new SalinityTiers(List.copyOf(tiers), Map.copyOf(membranes));
    }

    record Tier(int number, int power, int water, int color) {}

    private record Definition(Optional<ResourceLocation> membrane, int power, int water, int color, boolean enabled) {
        static final Codec<Definition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf("membrane").forGetter(Definition::membrane),
            Codec.intRange(1, 1_000_000).fieldOf("fe_per_tick").forGetter(Definition::power),
            Codec.intRange(1, SalinityEntity.CHARGE_PER_SALT).fieldOf("water_mb_per_tick").forGetter(Definition::water),
            SolarData.COLOR.optionalFieldOf("color", BASE_COLOR).forGetter(Definition::color),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Definition::enabled)
        ).apply(instance, Definition::new));
    }
}
