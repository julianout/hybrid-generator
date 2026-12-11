package fr.modpack.solarchimney;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

final class UpgradeCardRecipe extends CustomRecipe {
    UpgradeCardRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return card(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        var card = card(input);
        return card == null ? ItemStack.EMPTY : card.createStack();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModContent.UPGRADE_CARD_RECIPE.get();
    }

    private static UpgradeCards.Definition card(CraftingInput input) {
        if (input.ingredientCount() != 2) {
            return null;
        }
        boolean standardCard = false;
        ItemStack ingredient = ItemStack.EMPTY;
        for (var stack : input.items()) {
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(ModContent.UPGRADE_CARD.get())) {
                if (standardCard || !UpgradeCards.variant(stack).isEmpty()) {
                    return null;
                }
                standardCard = true;
            } else {
                ingredient = stack;
            }
        }
        return standardCard && !ingredient.isEmpty() ? UpgradeCards.forIngredient(ingredient, SolarConfig.settings()) : null;
    }
}
