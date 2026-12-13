package fr.modpack.solarchimney;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Leave the recipe search and its buttons below the last clickable row. */
record GeneratorLayout(boolean compact, boolean shortPanel) {
    static int available(int height) {
        var mods = net.neoforged.fml.ModList.get();
        return height - (mods.isLoaded("emi") || mods.isLoaded("jei") ? 22 : 0);
    }

    static int top(int height, int imageHeight) {
        return Math.max(0, Math.min((height - imageHeight) / 2, available(height) - imageHeight));
    }

    static GeneratorLayout forHeight(int height) {
        int space = available(height);
        return new GeneratorLayout(space < 240, space < 178);
    }

    // Only the readout scales. Inventory, module and card slots stay on the pixel grid.
    void moveDisplay(com.mojang.blaze3d.vertex.PoseStack pose) {
        pose.translate(0, displayOffset(), 0);
        if (shortPanel) {
            pose.translate(0, 27, 0);
            pose.scale(1, 0.78F, 1);
            pose.translate(0, -27, 0);
        }
    }

    int displayY(int localY) {
        int y = localY - displayOffset();
        return shortPanel ? 27 + (int) Math.floor((y - 27) / 0.78F) : y;
    }

    int width() { return compact ? 310 : 192; }
    int height() { return shortPanel ? 158 : compact ? 178 : 240; }
    int displayOffset() { return compact ? -22 : 0; }
    int inventoryY() { return compact ? height() - 79 : GeneratorMenu.INVENTORY_Y; }
    int cardsX() { return compact ? 188 : 12; }
    int cardsY() { return compact ? 44 : 124; }
    int cardsWidth() { return compact ? 110 : 168; }
    int titleX() { return compact ? 188 : 13; }
    int titleWidth() { return width() - 34 - titleX(); }
    int helpX() { return width() - 28; }

    void drawTitle(GuiGraphics graphics, Font font, Component title, int color) {
        int y = 11;
        for (var line : font.split(title, titleWidth())) {
            if (y + font.lineHeight > (compact ? cardsY() : 24)) break;
            graphics.drawString(font, line, titleX(), y, color, false);
            y += font.lineHeight;
        }
    }
}
