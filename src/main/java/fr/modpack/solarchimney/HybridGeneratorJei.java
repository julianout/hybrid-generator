package fr.modpack.solarchimney;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class HybridGeneratorJei implements IModPlugin {
    private static final RecipeType<GuidePages.Page> PLANS = type("turbine_plans");
    private static final RecipeType<GuidePages.Page> CARDS = type("upgrade_cards");
    private static final RecipeType<GuidePages.Page> FUELS = type("turbine_fuels");

    private static RecipeType<GuidePages.Page> type(String path) {
        return RecipeType.create(SolarChimney.ID, path, GuidePages.Page.class);
    }

    @Override
    public ResourceLocation getPluginUid() {
        return SolarChimney.id("guide");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var graphics = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(
            new Category(PLANS, graphics.createDrawableItemStack(new ItemStack(ModContent.TURBINE.get())), GuidePages.PLAN_HEIGHT),
            new Category(CARDS, graphics.createDrawableItemStack(new ItemStack(ModContent.UPGRADE_CARD.get())), GuidePages.CARD_HEIGHT),
            new Category(FUELS, graphics.createDrawableItemStack(new ItemStack(ModContent.COAL_BRIQUETTE.get())), GuidePages.FUEL_HEIGHT));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(PLANS, GuidePages.plans());
        registration.addRecipes(CARDS, GuidePages.cards());
        registration.addRecipes(FUELS, GuidePages.fuels());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(PLANS, ModContent.TURBINE.get());
        registration.addRecipeCatalysts(FUELS, ModContent.TURBINE.get());
        registration.addRecipeCatalysts(CARDS, ModContent.UPGRADE_CARD.get());
    }

    private record Category(RecipeType<GuidePages.Page> type, IDrawable icon, int height)
        implements IRecipeCategory<GuidePages.Page> {
        @Override public RecipeType<GuidePages.Page> getRecipeType() { return type; }
        @Override public Component getTitle() { return Component.translatable("emi.category.solar_chimney." + type.getUid().getPath()); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return GuidePages.WIDTH; }
        @Override public int getHeight() { return height; }
        @Override public ResourceLocation getRegistryName(GuidePages.Page page) { return page.id(); }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, GuidePages.Page page, IFocusGroup focus) {
            for (var slot : page.slots()) {
                builder.addInputSlot(slot.x(), slot.y()).addItemStacks(slot.items());
            }
            for (var ingredient : page.ingredients()) {
                builder.addInvisibleIngredients(RecipeIngredientRole.INPUT).addItemStacks(ingredient);
            }
        }

        @Override
        public void draw(GuidePages.Page page, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            page.draw(graphics);
        }
    }
}
