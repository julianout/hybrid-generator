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
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import org.jetbrains.annotations.Nullable;

record HeatRecoveryTiers(List<Tier> tiers, Map<Item, Tier> modules) {
    static final int LIMIT = 12;
    static final int DEFAULT_COLOR = 0xDE9A62;

    static HeatRecoveryTiers load(ResourceManager resources) {
        var files = SolarData.loadFiles(resources, "heat_recovery_tiers", Definition.CODEC,
            id -> id.getNamespace().equals(SolarChimney.ID));
        var tiers = new ArrayList<Tier>();
        var modules = new HashMap<Item, Tier>();
        for (int number = 1; number <= LIMIT; number++) {
            var definition = files.get(SolarChimney.id(Integer.toString(number)));
            if (definition == null || !definition.enabled()) break;
            Item module = definition.module().flatMap(BuiltInRegistries.ITEM::getOptional).orElse(Items.AIR);
            if (number == 1 ? definition.module().isPresent() : module == Items.AIR || modules.containsKey(module)) {
                LogUtils.getLogger().warn("Invalid module for heat recovery tier {}: {}", number, definition.module());
                break;
            }
            var tier = new Tier(number, definition.power(), TagKey.create(Registries.BLOCK, definition.heatSources()),
                definition.activeProperty(), definition.color(), definition.coolant());
            tiers.add(tier);
            if (module != Items.AIR) modules.put(module, tier);
        }
        return new HeatRecoveryTiers(List.copyOf(tiers), Map.copyOf(modules));
    }

    @Nullable Tier forModule(ItemStack module) {
        return module.isEmpty() ? (tiers.isEmpty() ? null : tiers.getFirst()) : modules.get(module.getItem());
    }

    record Tier(int number, int power, TagKey<Block> heatSources, String activeProperty, int color, Optional<Coolant> coolant) {
        boolean isHot(BlockState state) {
            return activeProperty.isEmpty() || state.getBlock().getStateDefinition().getProperty(activeProperty) instanceof BooleanProperty property
                && state.getValue(property);
        }
    }

    record Coolant(ResourceLocation fluid, int boost, int amount) {
        static final Codec<Coolant> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("fluid").forGetter(Coolant::fluid),
            Codec.intRange(1, 1_000_000).fieldOf("bonus_fe_per_tick").forGetter(Coolant::boost),
            Codec.intRange(1, HeatRecoveryEntity.CAPACITY).fieldOf("mb_per_tick").forGetter(Coolant::amount)
        ).apply(instance, Coolant::new));
    }

    private record Definition(Optional<ResourceLocation> module, int power, ResourceLocation heatSources, String activeProperty,
                              int color, Optional<Coolant> coolant, boolean enabled) {
        static final Codec<Definition> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.optionalFieldOf("module").forGetter(Definition::module),
            Codec.intRange(1, 1_000_000).fieldOf("fe_per_tick").forGetter(Definition::power),
            ResourceLocation.CODEC.fieldOf("heat_sources").forGetter(Definition::heatSources),
            Codec.STRING.optionalFieldOf("active_property", "lit").forGetter(Definition::activeProperty),
            SolarData.COLOR.optionalFieldOf("color", DEFAULT_COLOR).forGetter(Definition::color),
            Coolant.CODEC.optionalFieldOf("coolant").forGetter(Definition::coolant),
            Codec.BOOL.optionalFieldOf("enabled", true).forGetter(Definition::enabled)
        ).apply(instance, Definition::new));
    }
}
