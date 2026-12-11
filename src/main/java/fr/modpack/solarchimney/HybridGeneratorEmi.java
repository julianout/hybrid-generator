package fr.modpack.solarchimney;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

@EmiEntrypoint
public final class HybridGeneratorEmi implements EmiPlugin {
    @Override
    public void register(EmiRegistry registry) {
        var turbine = ModContent.TURBINE.get();
        var card = ModContent.UPGRADE_CARD.get();
        register(registry, "turbine_plans", turbine, turbine, GuidePages.plans(), GuidePages.PLAN_HEIGHT);
        register(registry, "upgrade_cards", card, card, GuidePages.cards(), GuidePages.CARD_HEIGHT);
        var fuels = GuidePages.fuels();
        register(registry, "turbine_fuels", ModContent.COAL_BRIQUETTE.get(), turbine, fuels, GuidePages.FUEL_HEIGHT);
        var alias = Component.translatable("guide.solar_chimney.fuel_search");
        for (var fuel : fuels) {
            registry.addAlias(ingredient(fuel.slots().getFirst().items()), alias);
        }
    }

    private static void register(EmiRegistry registry, String name, ItemLike icon, ItemLike workstation,
                                 List<GuidePages.Page> pages, int height) {
        if (pages.isEmpty()) {
            return;
        }
        var category = new EmiRecipeCategory(SolarChimney.id(name), EmiStack.of(icon));
        registry.addCategory(category);
        registry.addWorkstation(category, EmiStack.of(workstation));
        for (var page : pages) {
            registry.addRecipe(new GuideRecipe(category, page, height));
        }
    }

    private static EmiIngredient ingredient(List<ItemStack> items) {
        return EmiIngredient.of(items.stream().map(EmiStack::of).toList());
    }

    private record GuideRecipe(EmiRecipeCategory category, GuidePages.Page page, int height) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory() { return category; }
        @Override public ResourceLocation getId() { return SolarChimney.id("/" + page.id().getPath()); }
        @Override public List<EmiIngredient> getInputs() { return page.ingredients().stream().map(HybridGeneratorEmi::ingredient).toList(); }
        @Override public List<EmiStack> getOutputs() { return List.of(); }
        @Override public int getDisplayWidth() { return GuidePages.WIDTH; }
        @Override public int getDisplayHeight() { return height; }
        @Override public boolean supportsRecipeTree() { return false; }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addDrawable(0, 0, getDisplayWidth(), height, (graphics, x, y, delta) -> page.draw(graphics));
            for (var slot : page.slots()) {
                widgets.addSlot(ingredient(slot.items()), slot.x() - 1, slot.y() - 1);
            }
        }
    }
}
