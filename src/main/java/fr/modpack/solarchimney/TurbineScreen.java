package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

final class TurbineScreen extends AbstractContainerScreen<TurbineMenu> {
    private static final String KEY = "screen.solar_chimney.";
    private static final String BUILD = KEY + "assembly.";
    private static final int FRAME = 0xFF242424;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int RECESS = 0xFF888888;
    private static final int TRIM = 0xFF555555;
    private static final int HIGHLIGHT = 0xFFF2F2F2;
    private static final int TEXT = 0xFF202020;
    private static final int MUTED = 0xFF444444;
    private static final int GREEN = 0xFF245E3C;
    private static final int WARNING = 0xFF75420B;
    private static final int BAR_BACKGROUND = 0xFF292D2B;
    private static final int CARD_WIDTH = 80;

    private final TurbinePreview preview = new TurbinePreview();
    private final SolarBuildGuide buildGuide = new SolarBuildGuide();
    private NumberFormat numbers;
    private int previewX;
    private int previewY;
    private int previewWidth;
    private int previewHeight;
    private boolean rotating;
    private boolean showingGuide;
    private int guidePage;
    private Button guideToggle;
    private Button previousPage;
    private Button nextPage;
    private Button outlineToggle;
    private Button assemble;

    TurbineScreen(TurbineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        rotating = false;
        imageWidth = Math.min(width - 10, Math.clamp(width * 82 / 100, 310, 420));
        imageHeight = Math.min(height - 10, 230);
        super.init();
        quickCraftSlots.clear();
        isQuickCrafting = false;
        int right = rightPanel() - leftPos;
        menu.positionSlots(right + 5, 90, right + 1, imageHeight - 80);
        var language = minecraft.getLanguageManager().getSelected();
        numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag(language.replace('_', '-')));
        int left = leftPos + 9;
        int width = rightPanel() - leftPos - 18;
        int edge = left + width;
        int footer = topPos + imageHeight - 24;
        guideToggle = addRenderableWidget(Button.builder(Component.literal("?"), button -> {
            showingGuide = !showingGuide;
            if (showingGuide) {
                guidePage = Math.max(0, SolarBuildGuide.initialPage(menu));
            }
            updateGuideButtons();
        }).bounds(edge - 16, topPos + 31, 16, 16).tooltip(Tooltip.create(guideTitle("open"))).build());
        var outlines = Component.translatable(BUILD + "outlines");
        int outlinesWidth = font.width(outlines) + 10;
        outlineToggle = addRenderableWidget(Button.builder(outlines, button -> {
            if (AssemblyOutlines.toggle(menu) && minecraft.player != null) {
                minecraft.player.closeContainer();
            }
        }).bounds(edge - outlinesWidth - 19, topPos + 31, outlinesWidth, 16).build());
        assemble = addRenderableWidget(Button.builder(Component.translatable(BUILD + "button"), button -> {
            if (minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TurbineMenu.ASSEMBLE_BUTTON);
            }
        }).bounds(left, footer, width, 16).build());
        int pageWidth = Math.max(font.width(guideTitle("previous")), font.width(guideTitle("next"))) + 10;
        previousPage = addRenderableWidget(Button.builder(guideTitle("previous"), button -> changePage(-1))
            .bounds(left + 5, footer, pageWidth, 15).build());
        nextPage = addRenderableWidget(Button.builder(guideTitle("next"), button -> changePage(1))
            .bounds(edge - pageWidth - 5, footer, pageWidth, 15).build());
        updateGuideButtons();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateGuideButtons();
    }

    private void changePage(int offset) {
        guidePage = Math.clamp(guidePage + offset, 0, SolarBuildGuide.PAGES - 1);
        updateGuideButtons();
    }

    private void updateGuideButtons() {
        guideToggle.setTooltip(Tooltip.create(guideTitle(showingGuide ? "preview" : "open")));
        previousPage.visible = showingGuide;
        nextPage.visible = showingGuide;
        previousPage.active = guidePage > 0;
        nextPage.active = guidePage < SolarBuildGuide.PAGES - 1;
        var result = menu.assemblyResult();
        assemble.visible = !showingGuide && result != StarterAssembly.Result.COMPLETE;
        outlineToggle.visible = assemble.visible;
        assemble.active = result == StarterAssembly.Result.READY || result == StarterAssembly.Result.FAILED
            || result == StarterAssembly.Result.PROTECTED;
    }

    private static Component guideTitle(String key) {
        return Component.translatable(SolarBuildGuide.KEY + key);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty()) {
            Component hint = missingTooltip(mouseX, mouseY);
            if (hint != null) {
                graphics.renderTooltip(font, hint, mouseX, mouseY);
                return;
            }
            if (inside(mouseX, mouseY, rightPanel(), topPos + 6, 178, 17)) {
                hint = statusLabel();
            } else if (inside(mouseX, mouseY, rightPanel(), topPos + 50, CARD_WIDTH, 28)) {
                hint = rate(menu.potential());
            } else if (inside(mouseX, mouseY, rightPanel() + 85, topPos + 50, CARD_WIDTH, 28)) {
                hint = rate(menu.delivered());
            } else if (inside(mouseX, mouseY, rightPanel() + 170, topPos + 50, 8, imageHeight - 56)) {
                hint = Component.translatable(KEY + "output_ratio",
                    numbers.format(menu.delivered()), numbers.format(menu.potential()));
            }
            if (hint != null) {
                graphics.renderTooltip(font, hint, mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && !showingGuide && menu.getCarried().isEmpty() && overPreview(mouseX, mouseY)) {
            rotating = true;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (button == 0 && rotating) {
            preview.rotate(dx, dy);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && rotating) {
            rotating = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void removed() {
        preview.close();
        super.removed();
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        int right = x + imageWidth;
        int bottom = y + imageHeight;
        graphics.fill(x, y, right, bottom, FRAME);
        graphics.fill(x + 1, y + 1, right - 1, bottom - 1, TRIM);
        graphics.fill(x + 1, y + 1, right - 3, bottom - 3, HIGHLIGHT);
        graphics.fill(x + 3, y + 3, right - 3, bottom - 3, PANEL);
        graphics.fill(x + 7, y + 28, right - 7, y + 29, 0xFF9B9B9B);

        drawText(graphics, Component.translatable(KEY + "tier_title", title, menu.tier()),
            x + 8, y + 10, rightPanel() - x - 16, TEXT);
        var status = statusLabel();
        boolean generating = menu.reason() == SolarStructure.Reason.GENERATING;
        int statusWidth = Math.min(font.width(status), 170);
        int statusX = right - 8 - statusWidth;
        graphics.fill(statusX - 7, y + 12, statusX - 3, y + 16, generating ? GREEN : WARNING);
        drawText(graphics, status, statusX, y + 10, statusWidth, generating ? GREEN : WARNING);

        renderStructure(graphics, x + 9, y + 35, rightPanel() - x - 18, bottom, partialTick);
        renderProduction(graphics, rightPanel(), y, bottom);
        for (var slot : menu.slots) {
            frame(graphics, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
        }
    }

    private void renderStructure(GuiGraphics graphics, int x, int y, int width, int bottom, float partialTick) {
        var title = showingGuide ? guideTitle("open")
            : outlineToggle.visible || width < 160 ? Component.translatable(BUILD + "structure")
            : Component.translatable(KEY + "structure");
        int controlWidth = guideToggle.getWidth() + (outlineToggle.visible ? outlineToggle.getWidth() + 3 : 0);
        drawText(graphics, title, x, y, width - controlWidth - 3, TEXT);
        int top = y + 16;
        int details = imageHeight < 225 ? 24 : 0;
        int previewBottom = showingGuide ? bottom - 6 : assemble.visible ? bottom - 57 : bottom - 45 - details;
        frame(graphics, x - 1, top - 1, width + 2, previewBottom - top + 2);
        if (showingGuide) {
            buildGuide.render(graphics, font, menu, guidePage, x, top, width, previewBottom - top);
            return;
        }
        graphics.fill(x, top, x + width, previewBottom, 0xFF666666);

        previewX = x;
        previewY = top;
        previewWidth = width;
        previewHeight = previewBottom - top;
        preview.draw(graphics, menu, x, top, width, previewHeight, partialTick);
        if (assemble.visible) {
            renderAssemblyItems(graphics, x, bottom);
            return;
        }

        int diameter = menu.radius() == 0 ? 0 : menu.radius() * 2 + 1;
        var structure = menu.housingLayers() > 0 ? Component.translatable(KEY + "housing_layers", menu.housingLayers())
            : menu.usesMirrors() ? Component.translatable(KEY + "receiver_height", menu.height())
            : Component.translatable(KEY + "shaft", menu.height());
        var collectors = menu.usesMirrors() ? Component.translatable(KEY + "mirrors", menu.collectors())
            : Component.translatable(KEY + "canopy", diameter, diameter);
        var usable = Component.translatable(KEY + (menu.usesMirrors() ? "mirrors_clear" : "sunlit"), menu.sunlit(), menu.collectors());
        drawText(graphics, structure, x, bottom - 38 - details, width, MUTED);
        drawText(graphics, collectors, x, bottom - 26 - details, width, MUTED);
        drawText(graphics, usable, x, bottom - 14 - details, width, MUTED);
        if (details > 0) {
            drawText(graphics, bonusLabel(), x, bottom - 26, width, MUTED);
            drawText(graphics, outputLabel(), x, bottom - 14, width, MUTED);
        }
    }

    private boolean overPreview(double x, double y) {
        return x >= previewX && x < previewX + previewWidth && y >= previewY && y < previewY + previewHeight;
    }

    private void renderAssemblyItems(GuiGraphics graphics, int left, int bottom) {
        int x = left;
        boolean hasMissing = false;
        for (var part : StarterAssembly.Part.values()) {
            int missing = menu.missing(part);
            if (missing > 0) {
                var icon = new ItemStack(part.item());
                graphics.renderItem(icon, x, bottom - 43);
                graphics.renderItemDecorations(font, icon, x, bottom - 43, Integer.toString(missing));
                x += 20;
                hasMissing = true;
            }
        }
        var result = menu.assemblyResult();
        var label = Component.translatable(BUILD + result.name().toLowerCase(Locale.ROOT));
        drawText(graphics, label, left, bottom - (hasMissing ? 53 : 39), assemble.getWidth(),
            result == StarterAssembly.Result.READY ? GREEN : WARNING);
    }

    private Component missingTooltip(int mouseX, int mouseY) {
        if (!assemble.visible) {
            return null;
        }
        int x = assemble.getX();
        int y = topPos + imageHeight - 43;
        for (var part : StarterAssembly.Part.values()) {
            int missing = menu.missing(part);
            if (missing > 0) {
                if (inside(mouseX, mouseY, x, y, 18, 18)) {
                    return Component.translatable(BUILD + "need", missing, new ItemStack(part.item()).getHoverName());
                }
                x += 20;
            }
        }
        return null;
    }

    private void renderProduction(GuiGraphics graphics, int x, int y, int bottom) {
        drawText(graphics, Component.translatable(KEY + "generation"), x, y + 35, 165, TEXT);
        powerCard(graphics, x, y + 50, KEY + "available", menu.potential());
        powerCard(graphics, x + 85, y + 50, KEY + "delivered_short", menu.delivered());

        graphics.fill(x, y + 85, x + 165, y + 111, 0xFFB7B7B7);
        graphics.renderOutline(x, y + 85, 165, 26, TRIM);
        var fuel = menu.fuelTier() == 0 ? Component.translatable(KEY + "fuel") : Component.translatable(KEY + "fuel_detail",
            menu.fuelTier(), numbers.format(menu.fuelRate()));
        drawText(graphics, fuel, x + 27, y + 89, 134, TEXT);
        frame(graphics, x + 27, y + 101, 133, 6);
        graphics.fill(x + 28, y + 102, x + 159, y + 106, BAR_BACKGROUND);
        int filled = 131 * menu.fuelProgress() / 1_000;
        if (filled > 0) {
            graphics.fillGradient(x + 28, y + 102, x + 28 + filled, y + 106, 0xFFFFD798, 0xFFB96924);
        }

        if (imageHeight >= 225) {
            drawText(graphics, bonusLabel(), x, y + 118, 165, MUTED);
            drawText(graphics, outputLabel(), x, y + 129, 165, MUTED);
        }
        drawText(graphics, playerInventoryTitle, x, bottom - 92, 165, MUTED);
        renderDeliveryBar(graphics, x + 170, y + 50, bottom - 6);
    }

    private void renderDeliveryBar(GuiGraphics graphics, int x, int top, int bottom) {
        frame(graphics, x, top, 8, bottom - top);
        graphics.fill(x + 1, top + 1, x + 7, bottom - 1, BAR_BACKGROUND);
        if (menu.potential() <= 0) {
            return;
        }
        int filled = (int) ((bottom - top - 2L) * Math.min(menu.delivered(), menu.potential()) / menu.potential());
        if (filled > 0) {
            int fillTop = bottom - 1 - filled;
            graphics.fillGradient(x + 1, fillTop, x + 7, bottom - 1, 0xFF55FFA6, 0xFF25BE79);
            graphics.fill(x + 1, fillTop, x + 2, bottom - 1, 0xFF9AFFC8);
        }
    }

    private void powerCard(GuiGraphics graphics, int x, int y, String label, int energy) {
        frame(graphics, x, y, CARD_WIDTH, 28);
        graphics.fill(x + 1, y + 1, x + CARD_WIDTH - 1, y + 27, 0xFFB7B7B7);
        drawText(graphics, Component.translatable(label), x + 5, y + 4, CARD_WIDTH - 10, MUTED);
        drawText(graphics, rate(energy), x + 5, y + 16, CARD_WIDTH - 10, energy > 0 ? GREEN : TEXT);
    }

    private Component statusLabel() {
        if (assemble.visible && menu.reason() == SolarStructure.Reason.SHAFT_TOO_SHORT && menu.height() == 0) {
            return Component.translatable(BUILD + "pending");
        }
        if (menu.reason() == SolarStructure.Reason.CASING_INCOMPLETE) {
            return Component.translatable("status.solar_chimney.casing_incomplete", menu.missingHousingPieces());
        }
        return Component.translatable("status.solar_chimney." + menu.reason().name().toLowerCase(Locale.ROOT));
    }

    private Component bonusLabel() {
        return Component.translatable(KEY + "bonus", numbers.format(menu.tierBonus()));
    }

    private Component outputLabel() {
        return Component.translatable(KEY + "output", Component.translatable("direction.solar_chimney." + menu.output().getName()));
    }

    private Component rate(int energy) {
        return Component.translatable(KEY + "fe_per_tick", numbers.format(energy));
    }

    private void drawText(GuiGraphics graphics, Component text, int x, int y, int width, int color) {
        graphics.drawString(font, font.plainSubstrByWidth(text.getString(), width), x, y, color, false);
    }

    private int rightPanel() {
        return leftPos + imageWidth - 186;
    }

    private static void frame(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, RECESS);
        graphics.fill(x, y, x + width - 1, y + 1, TRIM);
        graphics.fill(x, y, x + 1, y + height - 1, TRIM);
        graphics.fill(x + 1, y + height - 1, x + width, y + height, HIGHLIGHT);
        graphics.fill(x + width - 1, y + 1, x + width, y + height, HIGHLIGHT);
    }

    private static boolean inside(int x, int y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}
}
