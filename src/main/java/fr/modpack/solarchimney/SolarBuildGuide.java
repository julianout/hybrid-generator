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
    private final ItemStack shaft = new ItemStack(ModContent.SHAFT.get());
    private final ItemStack collector = new ItemStack(ModContent.COLLECTOR.get());
    private final ItemStack redstone = new ItemStack(Items.REDSTONE);
    private final ItemStack hatch = new ItemStack(ModContent.SERVICE_HATCH.get());
    private final ItemStack casing = new ItemStack(ModContent.CONCENTRATOR_CASING.get());

    static int initialPage(TurbineMenu menu) {
        return switch (menu.reason()) {
            case SHAFT_TOO_SHORT, RECEIVER_REQUIRED -> 0;
            case CANOPY_TOO_SMALL, MIRRORS_MISSING -> 1;
            case CASING_INCOMPLETE -> 3;
            default -> -1;
        };
    }

    void render(GuiGraphics graphics, Font font, TurbineMenu menu, int page, int left, int top, int width, int height) {
        boolean mirrors = menu.design() == StarterAssembly.Design.MIRRORS;
        var title = Component.translatable(KEY + (page == 1 && !mirrors ? "canopy_title" : "title_" + page));
        var instruction = Component.translatable(switch (page) {
            case 1 -> !mirrors ? KEY + "canopy_text" : menu.minimumMirrors() == 4 && menu.assemblyReach() >= 4
                ? KEY + "text_1" : "tooltip.solar_chimney.heliostat";
            case 3 -> mirrors ? KEY + "text_3" : "tooltip.solar_chimney.shaft";
            default -> KEY + "text_" + page;
        });
        graphics.fill(left, top, left + width, top + height, 0xFFD8D8D8);
        graphics.drawString(font, title, left + 6, top + 6, TEXT, false);
        graphics.fill(left + 6, top + 17, left + width - 6, top + 18, 0xFF9B9B9B);
        var progress = Component.literal((page + 1) + "/" + PAGES);
        int footer = top + height - 14;
        int progressX = left + width - 6 - font.width(progress);
        graphics.drawString(font, progress, progressX, footer, MUTED, false);
        if (page == 1) {
            int present = menu.usesMirrors() == mirrors ? menu.collectors() : 0;
            int radius = menu.minimumMirrors() / 4;
            int needed = mirrors ? menu.minimumMirrors() : 4 * radius * (radius + 1);
            var count = Component.translatable(KEY + (mirrors ? "mirror_count" : "collector_count"), present, needed);
            if (font.width(count) > progressX - left - 10) count = Component.literal(present + "/" + needed);
            graphics.drawString(font, count, left + 6, footer, MUTED, false);
        }

        // Keep the text and counters when the diagram would crowd a short window.
        boolean wide = width >= 160;
        int textLeft = left + (wide ? 60 : 6);
        int textY = top + (wide ? 24 : 65);
        var lines = font.split(instruction, left + width - 6 - textLeft);
        if (textY + lines.size() * font.lineHeight <= footer - 2) {
            drawPlan(graphics, page, mirrors, wide ? left + 30 : left + width / 2, top + 43);
        } else {
            textLeft = left + 6;
            textY = top + 21;
            lines = font.split(instruction, width - 12);
        }
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(textLeft, textY, 0);
        float scale = Math.min(1F, (footer - 2F - textY) / (Math.max(1, lines.size()) * font.lineHeight));
        pose.scale(scale, scale, 1);
        if (scale < 1F) lines = font.split(instruction, (int) ((width - 12) / scale));
        int y = 0;
        for (var line : lines) {
            graphics.drawString(font, line, 0, y, TEXT, false);
            y += font.lineHeight;
        }
        pose.popPose();
    }

    private void drawPlan(GuiGraphics graphics, int page, boolean mirrors, int iconX, int iconY) {
        switch (page) {
            case 0 -> {
                graphics.renderItem(mirrors ? receiver : shaft, iconX - 8, iconY - 17);
                graphics.renderItem(turbine, iconX - 8, iconY + 1);
            }
            case 1 -> {
                if (mirrors) drawMirrorPlan(graphics, iconX, iconY);
                else {
                    graphics.renderItem(collector, iconX - 25, iconY - 8);
                    graphics.renderItem(shaft, iconX - 8, iconY - 8);
                    graphics.renderItem(collector, iconX + 9, iconY - 8);
                }
            }
            case 2 -> {
                graphics.renderItem(turbine, iconX - 17, iconY - 8);
                graphics.renderItem(redstone, iconX + 2, iconY - 8);
            }
            case 3 -> {
                graphics.renderItem(mirrors ? casing : turbine, iconX - 17, iconY - 8);
                graphics.renderItem(mirrors ? hatch : shaft, iconX + 2, iconY - 8);
            }
            case 4 -> {
                graphics.renderOutline(iconX - 17, iconY - 7, 14, 14, BLUE);
                graphics.renderOutline(iconX + 3, iconY - 7, 14, 14, RED);
            }
            default -> throw new IllegalArgumentException("Unknown build guide page " + page);
        }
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
