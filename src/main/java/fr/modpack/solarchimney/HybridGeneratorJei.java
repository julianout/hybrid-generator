package fr.modpack.solarchimney;

import java.util.ArrayList;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;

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
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        registration.registerSubtypeInterpreter(ModContent.UPGRADE_CARD.get(), new ISubtypeInterpreter<ItemStack>() {
            @Override public String getSubtypeData(ItemStack stack, UidContext context) { return UpgradeCards.variant(stack); }
            @Override public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) { return UpgradeCards.variant(stack); }
        });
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
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var crafts = new ArrayList<RecipeHolder<CraftingRecipe>>();
        for (var craft : GuidePages.cardCrafts(level.getRecipeManager())) {
            var inputs = NonNullList.of(Ingredient.EMPTY, Ingredient.of(ModContent.UPGRADE_CARD.get()),
                Ingredient.of(craft.materials().stream()));
            crafts.add(new RecipeHolder<>(craft.id(), new ShapelessRecipe("", CraftingBookCategory.MISC, craft.result(), inputs)));
        }
        registration.addRecipes(RecipeTypes.CRAFTING, crafts);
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
                var role = slot.catalyst() ? RecipeIngredientRole.CATALYST : RecipeIngredientRole.INPUT;
                builder.addSlot(role, slot.x(), slot.y()).addItemStacks(slot.items());
            }
        }

        @Override
        public void draw(GuidePages.Page page, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
            page.draw(graphics);
        }
    }
}
