package fr.modpack.solarchimney;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import org.jetbrains.annotations.Nullable;

final class UpgradeCards {
    static final int SLOT_COUNT = Item.DEFAULT_MAX_STACK_SIZE;
    static final int MAX_PERCENT_PER_CARD = Integer.MAX_VALUE / Item.DEFAULT_MAX_STACK_SIZE;
    private static final String VARIANT = "solar_chimney_upgrade";

    private UpgradeCards() {}

    static List<UnmodifiableConfig> defaults() {
        return List.of(defaultCard("efficiency", "item.solar_chimney.upgrade_card.efficiency", "#solar_chimney:recipe_ingredients/card_efficiency", 8, 0),
            defaultCard("storage", "item.solar_chimney.upgrade_card.storage", "#solar_chimney:recipe_ingredients/card_storage", 0, 100_000));
    }

    private static UnmodifiableConfig defaultCard(String id, String name, String ingredient, int fuelSaving, int storage) {
        var card = CommentedConfig.inMemory();
        card.set("id", id);
        card.set("name", name);
        card.set("enabled", false);
        card.set("color", id.equals("efficiency") ? "#FFA85C" : "#B88AFF");
        card.set("craftWith", ingredient);
        card.set("productionPercent", 0);
        card.set("fuelSavingPercent", fuelSaving);
        card.set("storageFe", storage);
        return card;
    }

    static Map<String, Definition> readDefinitions(List<? extends UnmodifiableConfig> entries) {
        var definitions = new LinkedHashMap<String, Definition>();
        for (var entry : entries) {
            String id = string(entry, "id");
            String name = string(entry, "name");
            String material = string(entry, "craftWith");
            if (id.equals("efficiency") && material.equals("minecraft:lapis_lazuli")) {
                material = "#solar_chimney:recipe_ingredients/card_efficiency";
            } else if (id.equals("storage") && material.equals("minecraft:iron_block")) {
                material = "#solar_chimney:recipe_ingredients/card_storage";
            }
            boolean ingredientTag = material.startsWith("#");
            var ingredient = material.isEmpty() ? null : ResourceLocation.tryParse(ingredientTag ? material.substring(1) : material);
            if (!id.matches("[a-z0-9_-]+") || name.isEmpty() || (!material.isEmpty() && ingredient == null)) {
                LogUtils.getLogger().warn("Ignoring invalid upgrade card definition '{}'", id);
                continue;
            }
            var effects = new Effects(number(entry, "productionPercent", MAX_PERCENT_PER_CARD),
                number(entry, "fuelSavingPercent", 100), number(entry, "storageFe", Integer.MAX_VALUE));
            var icon = Icon.fromConfig(string(entry, "icon"), id, effects);
            boolean builtIn = id.equals("efficiency") || id.equals("storage");
            boolean enabled = entry.get("enabled") instanceof Boolean value ? value : !builtIn;
            String color = string(entry, "color");
            int tint = color.matches("#?[0-9a-fA-F]{6}") ? Integer.parseInt(color.replace("#", ""), 16) : icon.color;
            int minimumTier = Math.max(1, number(entry, "minimumTier", SolarConfig.SHAFT_LIMIT + 1));
            if (definitions.putIfAbsent(id, new Definition(id, name, ingredient, ingredientTag, effects, enabled, minimumTier, icon, tint)) != null) {
                LogUtils.getLogger().warn("Ignoring duplicate upgrade card ID '{}'", id);
            }
        }
        return java.util.Collections.unmodifiableMap(definitions);
    }

    private static String string(UnmodifiableConfig entry, String key) {
        return entry.get(key) instanceof String value ? value.trim() : "";
    }

    private static int number(UnmodifiableConfig entry, String key, int maximum) {
        return entry.get(key) instanceof Number value ? Math.clamp(value.longValue(), 0, maximum) : 0;
    }

    static String variant(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getString(VARIANT);
    }

    @Nullable
    static Effects effects(ItemStack stack, SolarConfig.Settings settings) {
        return effects(stack, settings, Integer.MAX_VALUE);
    }

    @Nullable
    static Effects effects(ItemStack stack, SolarConfig.Settings settings, int tier) {
        if (settings.maxUpgradeCards() == 0 || !stack.is(ModContent.UPGRADE_CARD.get())) {
            return null;
        }
        String id = variant(stack);
        if (id.isEmpty()) {
            return settings.productionCardEnabled() && settings.upgradeBonusPerCard() > 0 && tier >= settings.productionCardMinimumTier()
                ? new Effects(settings.upgradeBonusPerCard(), 0, 0) : null;
        }
        var card = settings.upgradeCards().get(id);
        return card == null || !card.enabled() || tier < card.minimumTier() ? null : card.effects();
    }

    static int minimumTier(ItemStack stack, SolarConfig.Settings settings) {
        var id = variant(stack);
        if (id.isEmpty()) {
            return settings.productionCardMinimumTier();
        }
        var card = settings.upgradeCards().get(id);
        return card == null ? 1 : card.minimumTier();
    }

    @Nullable
    static Definition forIngredient(ItemStack ingredient, SolarConfig.Settings settings) {
        for (var card : settings.upgradeCards().values()) {
            if (card.enabled() && card.matches(ingredient)) {
                return card;
            }
        }
        return null;
    }

    static Icon icon(ItemStack stack) {
        var card = SolarConfig.settings().upgradeCards().get(variant(stack));
        return card == null ? Icon.PRODUCTION : card.icon();
    }

    static int tint(ItemStack stack) {
        var card = SolarConfig.settings().upgradeCards().get(variant(stack));
        return 0xFF000000 | (card == null ? Icon.PRODUCTION.color : card.color());
    }

    enum Icon {
        PRODUCTION(0F, 0x76E1CA), EFFICIENCY(0.5F, 0xFFA85C), STORAGE(1F, 0xB88AFF);

        final float predicate;
        final int color;

        Icon(float predicate, int color) {
            this.predicate = predicate;
            this.color = color;
        }

        private static Icon fromConfig(String icon, String id, Effects effects) {
            return switch (icon) {
                case "production" -> PRODUCTION;
                case "efficiency" -> EFFICIENCY;
                case "storage" -> STORAGE;
                default -> {
                    if (id.equals("efficiency")) yield EFFICIENCY;
                    if (id.equals("storage")) yield STORAGE;
                    if (effects.productionPercent() > 0) yield PRODUCTION;
                    if (effects.storageFe() > 0) yield STORAGE;
                    yield effects.fuelSavingPercent() > 0 ? EFFICIENCY : PRODUCTION;
                }
            };
        }
    }

    record Definition(String id, String name, @Nullable ResourceLocation ingredient, boolean ingredientTag, Effects effects,
                      boolean enabled, int minimumTier, Icon icon, int color) {
        Definition {
            enabled = enabled && !effects.equals(Effects.NONE);
        }

        boolean matches(ItemStack stack) {
            if (ingredient == null) {
                return false;
            }
            return ingredientTag ? stack.is(TagKey.create(Registries.ITEM, ingredient))
                : ingredient.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        }

        ItemStack createStack() {
            var stack = new ItemStack(ModContent.UPGRADE_CARD.get());
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(VARIANT, id));
            return stack;
        }

        Component displayName() {
            return name.startsWith("item.") ? Component.translatable(name) : Component.literal(name);
        }
    }

    record Effects(int productionPercent, int fuelSavingPercent, int storageFe) {
        static final Effects NONE = new Effects(0, 0, 0);

        int boost(int basePower) {
            return (int) Math.min(Integer.MAX_VALUE, basePower * (100L + productionPercent) / 100);
        }

        Effects add(Effects card, int count) {
            return new Effects((int) Math.min(Integer.MAX_VALUE, productionPercent + (long) card.productionPercent * count),
                Math.min(100, fuelSavingPercent + card.fuelSavingPercent * count),
                (int) Math.min(Integer.MAX_VALUE, storageFe + (long) card.storageFe * count));
        }
    }

    static final class CardItem extends Item {
        CardItem(Properties properties) {
            super(properties);
        }

        @Override
        public Component getName(ItemStack stack) {
            var card = SolarConfig.settings().upgradeCards().get(variant(stack));
            return card == null ? super.getName(stack) : card.displayName();
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            var settings = SolarConfig.settings();
            var effects = effects(stack, settings);
            if (effects == null) {
                tooltip.add(Component.translatable("tooltip.solar_chimney.upgrade_unknown").withStyle(ChatFormatting.GRAY));
                return;
            }
            if (effects.productionPercent() > 0) {
                tooltip.add(Component.translatable("tooltip.solar_chimney.upgrade_power", effects.productionPercent()).withStyle(ChatFormatting.GRAY));
            }
            if (effects.fuelSavingPercent() > 0) {
                tooltip.add(Component.translatable("tooltip.solar_chimney.upgrade_fuel", effects.fuelSavingPercent()).withStyle(ChatFormatting.GRAY));
            }
            if (effects.storageFe() > 0) {
                tooltip.add(Component.translatable("tooltip.solar_chimney.upgrade_storage", effects.storageFe()).withStyle(ChatFormatting.GRAY));
            }
            tooltip.add(Component.translatable("tooltip.solar_chimney.upgrade_minimum_tier", minimumTier(stack, settings))
                .withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("tooltip.solar_chimney.upgrade_limit", settings.maxUpgradeCards()).withStyle(ChatFormatting.GRAY));
        }
    }
}
