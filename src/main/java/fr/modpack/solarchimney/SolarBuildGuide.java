package fr.modpack.solarchimney;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class SolarBuildGuide {
    static final int PAGES = 5;
    static final String KEY = "screen.solar_chimney.guide.";
    private static final int TEXT = 0xFF202020;
    private static final int MUTED = 0xFF484848;
    private static final int MIRROR = 0xFF527789;
    private static final int CENTER = 0xFFAE7043;
    private static final int BEAM = 0xFFE6AD58;
    private static final int RED = 0xFFFF3630;
    private static final int BLUE = 0xFF2EBBFF;

    private final ItemStack turbine = new ItemStack(ModContent.TURBINE.get());
    private final ItemStack receiver = new ItemStack(ModContent.RECEIVER.get());
    private final ItemStack redstone = new ItemStack(Items.REDSTONE);
    private final ItemStack hatch = new ItemStack(ModContent.SERVICE_HATCH.get());
    private final ItemStack casing = new ItemStack(ModContent.CONCENTRATOR_CASING.get());

    static int initialPage(TurbineMenu menu) {
        return switch (menu.reason()) {
            case SHAFT_TOO_SHORT, RECEIVER_REQUIRED, CANOPY_TOO_SMALL -> 0;
            case MIRRORS_MISSING -> 1;
            case CASING_INCOMPLETE -> 3;
            default -> -1;
        };
    }

    void render(GuiGraphics graphics, Font font, TurbineMenu menu, int page, int left, int top, int width, int height) {
        graphics.fill(left, top, left + width, top + height, 0xFFD8D8D8);
        graphics.drawString(font, Component.translatable(KEY + "title_" + page), left + 6, top + 8, TEXT, false);
        graphics.fill(left + 6, top + 20, left + width - 6, top + 21, 0xFF9B9B9B);
        boolean wide = width >= 160;
        int iconX = wide ? left + 30 : left + width / 2;
        int iconY = wide ? top + 51 : top + 44;
        switch (page) {
            case 0 -> {
                graphics.renderItem(receiver, iconX - 8, iconY - 17);
                graphics.renderItem(turbine, iconX - 8, iconY + 1);
            }
            case 1 -> drawMirrorPlan(graphics, iconX, iconY);
            case 2 -> {
                graphics.renderItem(turbine, iconX - 17, iconY - 8);
                graphics.renderItem(redstone, iconX + 2, iconY - 8);
            }
            case 3 -> {
                graphics.renderItem(casing, iconX - 17, iconY - 8);
                graphics.renderItem(hatch, iconX + 2, iconY - 8);
            }
            case 4 -> {
                graphics.renderOutline(iconX - 17, iconY - 7, 14, 14, BLUE);
                graphics.renderOutline(iconX + 3, iconY - 7, 14, 14, RED);
            }
            default -> throw new IllegalArgumentException("Unknown build guide page " + page);
        }

        int textLeft = left + (wide ? 60 : 6);
        int textY = top + (wide ? 28 : 65);
        int textWidth = left + width - 6 - textLeft;
        var instruction = Component.translatable(KEY + "text_" + page);
        int maxY = top + height - 19;
        for (var line : font.split(instruction, textWidth)) {
            if (textY + 9 > maxY) {
                break;
            }
            graphics.drawString(font, line, textLeft, textY, TEXT, false);
            textY += 10;
        }
        if (page == 1 && textY + 11 <= maxY) {
            var count = Component.translatable(KEY + "mirror_count", menu.collectors(), menu.minimumMirrors());
            graphics.drawString(font, font.plainSubstrByWidth(count.getString(), textWidth), textLeft, textY + 1, MUTED, false);
        }
        var progress = Component.literal((page + 1) + " / " + PAGES);
        graphics.drawCenteredString(font, progress, left + width / 2, top + height - 14, TEXT);
    }

    private static void drawMirrorPlan(GuiGraphics graphics, int x, int y) {
        int grid = 4;
        for (int line = -4; line <= 4; line++) {
            int offset = line * grid;
            graphics.fill(x + offset, y - 17, x + offset + 1, y + 18, 0xFFBFBFBF);
            graphics.fill(x - 17, y + offset, x + 18, y + offset + 1, 0xFFBFBFBF);
        }
        graphics.fill(x - 16, y, x + 17, y + 1, BEAM);
        graphics.fill(x, y - 16, x + 1, y + 17, BEAM);
        point(graphics, x, y, CENTER);
        point(graphics, x - 16, y, MIRROR);
        point(graphics, x + 16, y, MIRROR);
        point(graphics, x, y - 16, MIRROR);
        point(graphics, x, y + 16, MIRROR);
    }

    private static void point(GuiGraphics graphics, int x, int y, int color) {
        graphics.fill(x - 3, y - 3, x + 4, y + 4, color);
    }
}
