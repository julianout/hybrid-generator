package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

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
    private static final int PANEL_WIDTH = 165;
    private static final int SLOT_PANEL_HEIGHT = 24;
    private static final int COOLED_FUEL_WIDTH = 91;
    private static final int COOLANT_PANEL = 96;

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
    private Button designToggle;
    private Button assemble;
    private Button prepareExtension;
    private Button purgeCoolant;
    private GeneratorCardPanel cards;
    private boolean compact;
    private boolean shortPanel;

    private int fuelTop() { return shortPanel ? 4 : compact ? 21 : 33; }
    private int fuelHeight() { return compact ? 26 : 44; }
    private int powerTop() { return fuelTop() + fuelHeight() + 3; }
    private int powerHeight() { return compact ? 17 : 28; }
    private int cardsTop() { return powerTop() + powerHeight() + (shortPanel ? 2 : 3); }

    TurbineScreen(TurbineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        rotating = false;
        imageWidth = Math.min(width - 10, Math.clamp(width * 82 / 100, 310, 420));
        int space = GeneratorLayout.available(height);
        compact = space < 238;
        shortPanel = space < 178;
        imageHeight = shortPanel ? 158 : compact ? 178 : 238;
        super.init();
        topPos = GeneratorLayout.top(height, imageHeight);
        quickCraftSlots.clear();
        isQuickCrafting = false;
        int right = rightPanel() - leftPos;
        menu.positionSlots(right + 5, fuelTop() + (compact ? 5 : 18), right + 1, imageHeight - 80);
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
        }).bounds(edge - 16, topPos + (shortPanel ? 17 : 31), 16, 16).tooltip(Tooltip.create(guideTitle("open"))).build());
        var outlines = Component.translatable(BUILD + "outlines");
        int outlinesWidth = Math.min(font.width(outlines) + 10, (width - 22) / 2);
        outlineToggle = addRenderableWidget(Button.builder(outlines, button -> {
            if (AssemblyOutlines.toggle(menu) && minecraft.player != null) {
                minecraft.player.closeContainer();
            }
        }).bounds(edge - outlinesWidth - 19, topPos + (shortPanel ? 17 : 31), outlinesWidth, 16).build());
        int designWidth = Math.min(width - 22 - outlinesWidth,
            Math.max(font.width(Component.translatable(BUILD + "canopy")), font.width(Component.translatable(BUILD + "mirrors"))) + 9);
        designToggle = addRenderableWidget(Button.builder(Component.translatable(BUILD + "canopy"), button -> {
            if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TurbineMenu.SWITCH_DESIGN_BUTTON);
        }).bounds(edge - outlinesWidth - designWidth - 22, topPos + (shortPanel ? 17 : 31), designWidth, 16).build());
        assemble = addRenderableWidget(Button.builder(Component.translatable(BUILD + "button"), button -> {
            if (minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TurbineMenu.ASSEMBLE_BUTTON);
            }
        }).bounds(left, footer, width, 16).build());
        prepareExtension = addRenderableWidget(Button.builder(Component.translatable(BUILD + "prepare_extension"), button -> {
            if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TurbineMenu.PREPARE_EXTENSION_BUTTON);
        }).bounds(left, footer, width, 16).build());
        int pageWidth = Math.min((width - 16) / 2, Math.max(font.width(guideTitle("previous")), font.width(guideTitle("next"))) + 10);
        previousPage = addRenderableWidget(Button.builder(guideTitle("previous"), button -> changePage(-1))
            .bounds(left + 5, footer, pageWidth, 15).build());
        nextPage = addRenderableWidget(Button.builder(guideTitle("next"), button -> changePage(1))
            .bounds(edge - pageWidth - 5, footer, pageWidth, 15).build());
        cards = new GeneratorCardPanel(menu, leftPos, topPos, right, cardsTop(), PANEL_WIDTH, this::addRenderableWidget, () -> {
            quickCraftSlots.clear();
            isQuickCrafting = false;
        });
        purgeCoolant = addRenderableWidget(Button.builder(Component.literal("×"), button -> {
            if (minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TurbineMenu.PURGE_COOLANT_BUTTON);
            }
        }).bounds(rightPanel() + (compact ? COOLANT_PANEL + 5 : PANEL_WIDTH - 17), topPos + fuelTop() + (compact ? 7 : 2), 14, 11)
            .tooltip(Tooltip.create(Component.translatable(KEY + "cooling_purge"))).build());
        purgeCoolant.visible = menu.incompatibleCoolant();
        updateGuideButtons();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        updateGuideButtons();
        cards.update();
        purgeCoolant.visible = menu.incompatibleCoolant();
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
        designToggle.visible = assemble.visible;
        designToggle.setMessage(Component.translatable(BUILD + (menu.design() == StarterAssembly.Design.CANOPY ? "canopy" : "mirrors")));
        designToggle.setTooltip(Tooltip.create(Component.translatable(BUILD + "switch_design").append("\n")
            .append(Component.translatable(BUILD + "plan_power", numbers.format(menu.assemblyPower())))));
        assemble.active = result == StarterAssembly.Result.READY || result == StarterAssembly.Result.FAILED
            || result == StarterAssembly.Result.PROTECTED;
        int clear = menu.plannedClearMirrors();
        var action = Component.translatable(BUILD + "button");
        if (clear >= 0 && menu.design() == StarterAssembly.Design.MIRRORS) {
            action.append(" · " + clear + "/" + menu.minimumMirrors());
            assemble.setTooltip(Tooltip.create(Component.translatable(KEY + "guide.mirror_count", clear, menu.minimumMirrors())));
        } else {
            assemble.setTooltip(null);
        }
        assemble.setMessage(action);
        var extension = menu.extensionResult();
        prepareExtension.visible = !showingGuide && !assemble.visible && extension != StarterAssembly.Result.COMPLETE;
        prepareExtension.active = extension == StarterAssembly.Result.READY;
        var hint = extension == StarterAssembly.Result.BLOCKED || extension == StarterAssembly.Result.PROTECTED
            || extension == StarterAssembly.Result.UNLOADED ? Component.translatable(BUILD + extension.name().toLowerCase(Locale.ROOT))
            : Component.translatable(BUILD + "extension_cost", menu.extensionCost(), menu.extensionMissing(),
                menu.extensionShaft().getHoverName().copy().withColor(menu.extensionShaftMissing() ? 0xFF7777 : 0xAAEEAA));
        prepareExtension.setTooltip(Tooltip.create(hint));
    }

    private static Component guideTitle(String key) {
        return Component.translatable(SolarBuildGuide.KEY + key);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (cards.inactiveTooltip(graphics, font, mouseX, mouseY, leftPos, topPos)) return;
        renderTooltip(graphics, mouseX, mouseY);
        if (menu.getCarried().isEmpty()) {
            Component hint = missingTooltip(mouseX, mouseY);
            if (hint != null) {
                graphics.renderTooltip(font, hint, mouseX, mouseY);
                return;
            }
            if (shortPanel ? inside(mouseX, mouseY, leftPos, topPos, rightPanel() - leftPos, 16)
                : inside(mouseX, mouseY, rightPanel(), topPos + 5, PANEL_WIDTH, fuelTop() - 5)) {
                hint = statusLabel();
            } else if (hoveredSlot == menu.getSlot(TurbineMenu.FUEL_RETURN_SLOT)) {
                if (!hoveredSlot.hasItem()) hint = Component.translatable(KEY + "fuel_return_slot");
            } else if (inside(mouseX, mouseY, rightPanel(), topPos + fuelTop(),
                menu.coolingEnabled() ? COOLED_FUEL_WIDTH : PANEL_WIDTH, fuelHeight())
                && !(hoveredSlot == menu.getSlot(TurbineMenu.FUEL_SLOT) && hoveredSlot.hasItem())) {
                hint = menu.fuelTier() == 0 ? Component.translatable(KEY + "fuel") : Component.translatable(KEY + "fuel_detail",
                    menu.fuelTier(), numbers.format(menu.fuelRate()));
            } else if (menu.coolingEnabled() && inside(mouseX, mouseY, rightPanel() + COOLANT_PANEL, topPos + fuelTop(),
                PANEL_WIDTH - COOLANT_PANEL, fuelHeight()) && !(purgeCoolant.visible && purgeCoolant.isMouseOver(mouseX, mouseY))) {
                int amount = menu.coolantAmount();
                var name = amount == 0 ? Component.translatable(KEY + "cooling_empty") : menu.coolantFluid().getFluidType().getDescription();
                var lines = new ArrayList<Component>();
                lines.add(Component.translatable(KEY + "cooling_amount", name, numbers.format(amount),
                    numbers.format(SolarConfig.machines().solar())));
                lines.add(Component.translatable(KEY + "cooling_heat", 100 * menu.coolingHeat() / TurbineCooling.MAX_HEAT));
                lines.add(Component.translatable(KEY + (menu.incompatibleCoolant() ? "cooling_wrong_tier" : "cooling_fill")));
                graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            } else if (inside(mouseX, mouseY, rightPanel(), topPos + powerTop(), PANEL_WIDTH, powerHeight())) {
                var lines = new ArrayList<Component>();
                lines.add(Component.translatable(KEY + "max_production", numbers.format(menu.production())));
                lines.add(Component.translatable(KEY + "delivered_short").append(" · ").append(rate(menu.delivered())));
                if (menu.discharged() > 0) lines.add(Component.translatable(KEY + "discharge", numbers.format(menu.discharged())));
                addStorage(lines);
                graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            } else if (cards.visible() && inside(mouseX, mouseY, rightPanel(), topPos + cardsTop(), PANEL_WIDTH, SLOT_PANEL_HEIGHT)
                && !(hoveredSlot != null && hoveredSlot.hasItem())) {
                var lines = new ArrayList<Component>();
                lines.add(Component.translatable(KEY + "upgrade_limit", menu.installedCards(), menu.maxUpgradeCards()));
                if (menu.upgradeBonusPercent() > 0) {
                    lines.add(Component.translatable(KEY + "upgrade_power", numbers.format(menu.upgradeBonusPercent())));
                }
                if (menu.fuelSavingPercent() > 0) {
                    lines.add(Component.translatable(KEY + "upgrade_fuel", menu.fuelSavingPercent()));
                }
                addStorage(lines);
                graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            }
            if (hint != null) {
                graphics.renderTooltip(font, hint, mouseX, mouseY);
            }
        }
    }

    private void addStorage(ArrayList<Component> lines) {
        int stored = menu.bufferedEnergy();
        int capacity = menu.storageCapacity();
        if (capacity > 0) {
            lines.add(Component.translatable(KEY + "upgrade_storage", numbers.format(Math.min(stored, capacity)), numbers.format(capacity)));
        }
        if (stored > capacity) lines.add(Component.translatable(KEY + "storage_pending", numbers.format(stored - capacity)));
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
        if (!shortPanel) graphics.fill(x + 7, y + fuelTop() - 5, right - 7, y + fuelTop() - 4, 0xFF9B9B9B);

        int headerY = y + (compact ? 6 : 10);
        drawText(graphics, Component.translatable(KEY + "tier_title", title, menu.tier()),
            x + 8, headerY, rightPanel() - x - 16, TEXT);
        var status = statusLabel();
        boolean generating = menu.generated() > 0 && !menu.throttledByHeat();
        int statusWidth = shortPanel ? 0 : Math.min(font.width(status), PANEL_WIDTH);
        int statusX = shortPanel ? rightPanel() - 3 : right - 8 - statusWidth;
        graphics.fill(statusX - 7, headerY + 2, statusX - 3, headerY + 6, generating ? GREEN : WARNING);
        if (!shortPanel) drawText(graphics, status, statusX, headerY, statusWidth, generating ? GREEN : WARNING);

        renderStructure(graphics, x + 9, y + (shortPanel ? 21 : 35), rightPanel() - x - 18, bottom, partialTick);
        renderProduction(graphics, rightPanel(), y, bottom);
        for (var slot : menu.slots) {
            if (slot.isActive()) {
                frame(graphics, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
            }
        }
    }

    private void renderStructure(GuiGraphics graphics, int x, int y, int width, int bottom, float partialTick) {
        var title = showingGuide ? guideTitle("open")
            : outlineToggle.visible || width < 160 ? Component.translatable(BUILD + "structure")
            : Component.translatable(KEY + "structure");
        int controlWidth = guideToggle.getWidth() + (outlineToggle.visible ? outlineToggle.getWidth() + 3 : 0)
            + (designToggle.visible ? designToggle.getWidth() + 3 : 0);
        if (width - controlWidth > 6) drawText(graphics, title, x, y, width - controlWidth - 3, TEXT);
        int top = y + 16;
        int previewBottom = assemble.visible ? bottom - 57 : prepareExtension.visible || showingGuide ? bottom - 27 : bottom - 6;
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
        }
    }

    private boolean overPreview(double x, double y) {
        return x >= previewX && x < previewX + previewWidth && y >= previewY && y < previewY + previewHeight;
    }

    private void renderAssemblyItems(GuiGraphics graphics, int left, int bottom) {
        int x = left;
        boolean hasMissing = false;
        for (var part : StarterAssembly.Part.values()) {
            int required = menu.required(part);
            if (required > 0) {
                var icon = new ItemStack(part.item());
                graphics.renderItem(icon, x, bottom - 43);
                graphics.renderItemDecorations(font, icon, x, bottom - 43, Integer.toString(required));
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
            int required = menu.required(part);
            if (required > 0) {
                if (inside(mouseX, mouseY, x, y, 18, 18)) {
                    int missing = menu.missing(part);
                    return missing == 0 ? Component.translatable(BUILD + "need", required, part.item().getDefaultInstance().getHoverName())
                        : Component.translatable(BUILD + "need_missing", required, part.item().getDefaultInstance().getHoverName(), missing);
                }
                x += 20;
            }
        }
        return null;
    }

    private void renderProduction(GuiGraphics graphics, int x, int y, int bottom) {
        int powerY = y + powerTop();
        int production = menu.generated();
        frame(graphics, x, powerY, PANEL_WIDTH, powerHeight());
        graphics.fill(x + 1, powerY + 1, x + PANEL_WIDTH - 1, powerY + powerHeight() - 1, 0xFFB7B7B7);
        var amount = rate(production);
        int amountX = compact ? Math.max(5, PANEL_WIDTH - 5 - font.width(amount)) : 5;
        drawText(graphics, Component.translatable(KEY + "generation"), x + 5, powerY + 4,
            compact ? Math.max(0, amountX - 9) : PANEL_WIDTH - 10, MUTED);
        drawText(graphics, amount, x + amountX, powerY + (compact ? 4 : 16), PANEL_WIDTH - 10, production > 0 ? GREEN : TEXT);

        int fuelY = y + fuelTop();
        int fuelWidth = menu.coolingEnabled() ? COOLED_FUEL_WIDTH : PANEL_WIDTH;
        int gaugePanelHeight = fuelHeight();
        int gaugeY = fuelY + (compact ? 3 : 14);
        graphics.fill(x, fuelY, x + fuelWidth, fuelY + gaugePanelHeight, 0xFFB7B7B7);
        graphics.renderOutline(x, fuelY, fuelWidth, gaugePanelHeight, TRIM);
        if (!compact) drawText(graphics, Component.translatable(KEY + "fuel"), x + 5, fuelY + 3, fuelWidth - 10, TEXT);
        graphics.drawString(font, "›", x + 24, fuelY + (compact ? 9 : 22), MUTED, false);
        renderGauge(graphics, x + fuelWidth - 21, gaugeY, 16,
            menu.fuelProgress(), 1000, 0xFFFFD798, 0xFFB96924);
        if (menu.coolingEnabled()) {
            int coolantX = x + COOLANT_PANEL;
            int coolantWidth = PANEL_WIDTH - COOLANT_PANEL;
            graphics.fill(coolantX, fuelY, coolantX + coolantWidth, fuelY + gaugePanelHeight, 0xFFB7B7B7);
            graphics.renderOutline(coolantX, fuelY, coolantWidth, gaugePanelHeight, TRIM);
            if (!compact || !purgeCoolant.visible) {
                drawText(graphics, Component.translatable(KEY + "cooling_label"), coolantX + 5, fuelY + (compact ? 9 : 3),
                    coolantWidth - (compact ? 28 : purgeCoolant.visible ? 23 : 10), menu.incompatibleCoolant() ? WARNING : TEXT);
            }
            int tint = menu.coolantColor();
            int rgb = (tint == -1 ? IClientFluidTypeExtensions.of(menu.coolantFluid().getFluidType()).getTintColor() : tint) & 0xFFFFFF;
            renderGauge(graphics, coolantX + coolantWidth - 21, gaugeY, 16, menu.coolantAmount(),
                SolarConfig.machines().solar(), 0xFF000000 | rgb, 0xFF000000 | (rgb & 0xFEFEFE) >> 1);
        }
        cards.background(graphics, leftPos, topPos);
        cards.labels(graphics, font, leftPos, topPos);

        if (!compact) drawText(graphics, playerInventoryTitle, x, bottom - 92, PANEL_WIDTH, MUTED);
    }

    private void renderGauge(GuiGraphics graphics, int x, int y, int width, int amount, int capacity, int topColor, int bottomColor) {
        int bodyTop = y + 3;
        int bodyBottom = y + (compact ? 20 : 26);
        int center = x + width / 2;
        graphics.fill(center - 4, y, center + 4, bodyTop, TRIM);
        graphics.fill(center - 3, y + 1, center + 3, bodyTop, RECESS);
        frame(graphics, x, bodyTop, width, bodyBottom - bodyTop);
        graphics.fill(x + 1, bodyTop + 1, x + width - 1, bodyBottom - 1, BAR_BACKGROUND);

        int left = x + 2;
        int right = x + width - 2;
        int top = bodyTop + 2;
        int bottom = bodyBottom - 2;
        graphics.fill(left, top, right, bottom, 0xFF484E4B);
        int filled = amount <= 0 ? 0 : Math.clamp((bottom - top) * amount / capacity, 1, bottom - top);
        if (filled > 0) {
            graphics.fillGradient(left, bottom - filled, right, bottom, topColor, bottomColor);
        }
        for (int divider = top + 4; divider < bottom - 1; divider += 5) {
            graphics.fill(left, divider, right, divider + 1, BAR_BACKGROUND);
        }
    }

    private Component statusLabel() {
        if (assemble.visible && menu.reason() == SolarStructure.Reason.SHAFT_TOO_SHORT && menu.height() == 0) {
            return Component.translatable(BUILD + "pending");
        }
        if (menu.reason() == SolarStructure.Reason.CASING_INCOMPLETE) {
            return Component.translatable("status.solar_chimney.casing_incomplete", menu.missingHousingPieces());
        }
        if (menu.throttledByHeat() && (menu.reason() == SolarStructure.Reason.GENERATING
            || menu.reason() == SolarStructure.Reason.FUEL_GENERATING)) {
            return Component.translatable("status.solar_chimney.heat_throttled");
        }
        if (menu.production() > 0 && menu.generated() == 0 && menu.delivered() == 0) return Component.translatable(KEY + "no_energy_demand");
        return Component.translatable("status.solar_chimney." + menu.reason().name().toLowerCase(Locale.ROOT));
    }

    private Component rate(int energy) {
        return Component.translatable(KEY + "fe_per_tick", numbers.format(energy));
    }

    private void drawText(GuiGraphics graphics, Component text, int x, int y, int width, int color) {
        graphics.drawString(font, font.plainSubstrByWidth(text.getString(), width), x, y, color, false);
    }

    private int rightPanel() {
        return leftPos + imageWidth - 174;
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
