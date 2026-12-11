package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

final class HeatRecoveryScreen extends AbstractContainerScreen<HeatRecoveryMenu> {
    private static final String KEY = "screen.solar_chimney.heat.";
    private static final int FRAME = 0xFF242424;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int RECESS = 0xFF888888;
    private static final int HIGHLIGHT = 0xFFF2F2F2;
    private static final int DISPLAY = 0xFF29343C;
    private static final int TEXT = 0xFF202020;
    private static final int WATER = 0xFF4F9CA9;
    private static final int COPPER = 0xFFAF784E;
    private static final int VENT = 0xFF6D7C83;

    private GeneratorCardPanel cards;
    private NumberFormat numbers;
    private boolean help;
    private int cycle;

    HeatRecoveryScreen(HeatRecoveryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 192;
        imageHeight = 240;
        inventoryLabelX = GeneratorMenu.INVENTORY_X - 1;
        inventoryLabelY = GeneratorMenu.INVENTORY_Y - 11;
    }

    @Override protected void init() {
        super.init();
        numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-')));
        cards = new GeneratorCardPanel(menu, leftPos, topPos, 12, 124, 168, this::addRenderableWidget, () -> {
            quickCraftSlots.clear();
            isQuickCrafting = false;
        });
        addRenderableWidget(Button.builder(Component.literal("?"), button -> help = !help)
            .bounds(leftPos + 164, topPos + 7, 16, 15).tooltip(Tooltip.create(text("help"))).build());
    }

    @Override protected void containerTick() {
        super.containerTick();
        cards.update();
        if (menu.production() > 0) cycle = (cycle + 1) % 28;
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float tick) {
        super.render(graphics, mouseX, mouseY, tick);
        renderTooltip(graphics, mouseX, mouseY);
        cards.tooltip(graphics, font, mouseX, mouseY, leftPos, topPos);
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        if (help || !menu.getCarried().isEmpty()) return;
        if (y >= 30 && y < 47 && x >= 14 && x < 178) {
            graphics.renderTooltip(font, text("potential", numbers.format(menu.potential())), mouseX, mouseY);
        } else if (menu.hasCoolant() && x >= 159 && x < 177 && y >= 54 && y <= 102) {
            var fluid = menu.coolantFluid();
            var name = fluid == Fluids.EMPTY ? text("coolant_generic") : fluid.getFluidType().getDescription();
            graphics.renderTooltip(font, text("coolant", name, numbers.format(menu.coolant()), numbers.format(HeatRecoveryEntity.CAPACITY)), mouseX, mouseY);
        } else if (menu.hasModuleSlot() && x >= HeatRecoveryMenu.MODULE_X && x < HeatRecoveryMenu.MODULE_X + 16
            && y >= HeatRecoveryMenu.MODULE_Y && y < HeatRecoveryMenu.MODULE_Y + 16 && !menu.getSlot(0).hasItem()) {
            graphics.renderTooltip(font, text("module"), mouseX, mouseY);
        }
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(leftPos, topPos, 0);
        graphics.fill(0, 0, imageWidth, imageHeight, FRAME);
        graphics.fill(2, 2, imageWidth - 2, imageHeight - 2, PANEL);
        graphics.hLine(2, imageWidth - 3, 2, HIGHLIGHT);
        graphics.hLine(2, imageWidth - 3, imageHeight - 3, RECESS);
        graphics.fill(12, 27, 180, 118, FRAME);
        graphics.fill(13, 28, 179, 117, DISPLAY);
        graphics.hLine(17, 174, 46, VENT);
        if (!help) {
            graphics.fill(26, 70, 106, 85, 0xFF503B30);
            graphics.fill(26, 73, 106, 81, COPPER);
            graphics.fill(58, 52, 104, 100, FRAME);
            for (int fin = 0; fin < 5; fin++) {
                int x = 60 + fin * 9;
                graphics.fill(x, 54, x + 7, 97, VENT);
                graphics.vLine(x, 55, 74, HIGHLIGHT);
                graphics.fill(x + 2, 80, x + 6, 95, 0xFF414D53);
            }
            if (menu.production() > 0) {
                int y = 93 - cycle;
                for (int fin = 0; fin < 5; fin++) {
                    int x = 62 + fin * 9;
                    graphics.hLine(x, x + 3, y, 0xFF000000 | menu.color());
                }
                int x = 27 + cycle;
                graphics.fill(x, 74, x + 5, 80, 0xFFFFBE75);
            }

            if (menu.hasCoolant()) {
                graphics.fill(160, 54, 174, 102, VENT);
                graphics.fill(161, 55, 173, 101, FRAME);
                int fill = menu.coolant() * 43 / HeatRecoveryEntity.CAPACITY;
                if (fill > 0) {
                    int tint = IClientFluidTypeExtensions.of(menu.coolantFluid().getFluidType()).getTintColor();
                    int color = tint == -1 ? WATER : 0xFF000000 | tint;
                    graphics.fill(162, 100 - fill, 172, 100, color);
                    graphics.hLine(162, 171, 100 - fill, color | 0x00303030);
                }
                for (int mark = 0; mark < 4; mark++) {
                    graphics.hLine(169, 171, 61 + mark * 10, HIGHLIGHT);
                }
            }
        }
        cards.background(graphics);
        for (var slot : menu.slots) {
            if (!slot.isActive()) continue;
            int x = slot.x;
            int y = slot.y;
            graphics.fill(x - 1, y - 1, x + 17, y + 17, HIGHLIGHT);
            graphics.fill(x - 1, y - 1, x + 16, y + 16, RECESS);
        }
        pose.popPose();
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 13, 11, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
        cards.labels(graphics, font);
        graphics.drawString(font, text("output", numbers.format(menu.production())), 18, 33, HIGHLIGHT, false);
        if (menu.tier() > 0) {
            String tier = "T" + menu.tier();
            graphics.drawString(font, tier, 175 - font.width(tier), 33, 0xFF000000 | menu.color(), false);
        }
        if (help) {
            graphics.drawWordWrap(font, text("guide"), 18, 52, menu.hasModuleSlot() ? 103 : 156, HIGHLIGHT);
        } else if (menu.state() != HeatRecoveryEntity.State.RUNNING) {
            var hint = text(menu.state().name().toLowerCase(Locale.ROOT));
            graphics.drawString(font, hint, (imageWidth - font.width(hint)) / 2, 106, 0xFFFFC77D, false);
        }
    }

    private static Component text(String key, Object... args) { return Component.translatable(KEY + key, args); }
}
