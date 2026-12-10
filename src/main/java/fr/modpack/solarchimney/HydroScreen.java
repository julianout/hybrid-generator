package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

final class HydroScreen extends AbstractContainerScreen<HydroMenu> {
    private static final String KEY = "screen.solar_chimney.hydro.";
    private static final int FRAME = 0xFF242424;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int RECESS = 0xFF888888;
    private static final int HIGHLIGHT = 0xFFF2F2F2;
    private static final int TEXT = 0xFF202020;
    private static final int MUTED = 0xFF444444;
    private static final int DISPLAY = 0xFF29343C;
    private static final int DISPLAY_TEXT = 0xFFEDF6F7;
    private static final int DISPLAY_MUTED = 0xFFBACAD1;
    private static final int STEEL = 0xFF68808B;
    private static final int CHANNEL = 0xFF1F2D37;
    private static final int WATER = 0xFF3B8EAA;
    private static final int FOAM = 0xFFB4E9EF;
    private static final int WARNING = 0xFFFFC77D;
    private static final int MATERIAL_Y = 97;
    private static final int MATERIAL_SIZE = 23;

    private Button assemble;
    private Button helpButton;
    private NumberFormat numbers;
    private boolean help;
    private GeneratorCardPanel cards;

    HydroScreen(HydroMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 192;
        imageHeight = 240;
        inventoryLabelX = 15;
        inventoryLabelY = HydroMenu.INVENTORY_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-')));
        cards = new GeneratorCardPanel(menu, leftPos, topPos, 12, 124, 168, this::addRenderableWidget, () -> {
            quickCraftSlots.clear();
            isQuickCrafting = false;
        });
        assemble = addRenderableWidget(new PanelButton(leftPos + 97, topPos + 99, 82, 17, text("build", menu.target()), button -> {
            if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, HydroMenu.ASSEMBLE);
        }));
        helpButton = addRenderableWidget(new PanelButton(leftPos + 164, topPos + 7, 16, 15, Component.literal("?"), button -> {
            help = !help;
            updateButtons();
        }));
        updateButtons();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        cards.update();
        updateButtons();
    }

    private void updateButtons() {
        var state = menu.assembly();
        assemble.visible = !help && menu.target() > 0 && state != HydroStructure.Assembly.COMPLETE;
        assemble.setMessage(text("build", menu.target()));
        assemble.active = assemble.visible && state == HydroStructure.Assembly.READY;
        for (int i = 0; i < HydroMenu.MAX_MATERIALS; i++) {
            if (menu.missing(i) > 0) assemble.active = false;
        }
        assemble.setTooltip(state == HydroStructure.Assembly.BLOCKED ? Tooltip.create(text("obstructed")) : null);
        helpButton.setMessage(Component.literal(help ? "‹" : "?"));
        helpButton.setTooltip(Tooltip.create(text(help ? "back" : "help")));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        cards.tooltip(graphics, font, mouseX, mouseY, leftPos, topPos);
        if (help || !menu.getCarried().isEmpty()) return;

        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        if (assemble.visible && y >= MATERIAL_Y && y < MATERIAL_Y + MATERIAL_SIZE) {
            for (int i = 0; i < HydroMenu.MAX_MATERIALS; i++) {
                int start = materialX(i);
                var stack = menu.material(i);
                if (!stack.isEmpty() && x >= start && x < start + MATERIAL_SIZE) {
                    int missing = menu.missing(i);
                    var hint = missing == 0 ? text("material_ready", stack.getCount(), stack.getHoverName())
                        : text("material", stack.getCount(), stack.getHoverName(), missing);
                    graphics.renderTooltip(font, hint, mouseX, mouseY);
                    return;
                }
            }
        }
        if (x >= 13 && x < 179 && y >= 28 && y < 93) {
            var status = menu.flow() == HydroStructure.Flow.RUNNING && menu.production() == 0
                ? Component.translatable("screen.solar_chimney.no_energy_demand") : text(menu.flow().name().toLowerCase(Locale.ROOT));
            graphics.renderComponentTooltip(font, java.util.List.of(status,
                Component.translatable("screen.solar_chimney.max_production", numbers.format(menu.power())),
                text("water_buffer", numbers.format(menu.waterAmount()), numbers.format(HydroIntakeEntity.CAPACITY)),
                text("water_rate", numbers.format(menu.waterRate()))), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(leftPos, topPos, 0);
        graphics.fill(0, 0, imageWidth, imageHeight, FRAME);
        graphics.fill(2, 2, imageWidth - 2, imageHeight - 2, PANEL);
        graphics.hLine(2, imageWidth - 3, 2, HIGHLIGHT);
        graphics.hLine(2, imageWidth - 3, imageHeight - 3, RECESS);
        graphics.hLine(12, 179, 24, RECESS);
        graphics.fill(12, 28, 180, help ? 117 : 94, FRAME);
        graphics.fill(13, 29, 179, help ? 116 : 93, DISPLAY);
        if (!help) {
            graphics.fill(14, 30, 70, 92, 0xFF34444E);
            var level = minecraft.level;
            float time = (level == null ? 0 : level.getGameTime() % 3_600) + partialTick;
            drawSchematic(graphics, menu.flow(), time);
            if (assemble.visible) {
                for (int i = 0; i < HydroMenu.MAX_MATERIALS; i++) {
                    if (menu.material(i).isEmpty()) continue;
                    int x = materialX(i);
                    graphics.fill(x, MATERIAL_Y, x + MATERIAL_SIZE, MATERIAL_Y + MATERIAL_SIZE, RECESS);
                    graphics.fill(x + 1, MATERIAL_Y + 1, x + MATERIAL_SIZE - 1, MATERIAL_Y + MATERIAL_SIZE - 1, 0xFFD8D8D8);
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

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), 144), 13, 11, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, MUTED, false);
        cards.labels(graphics, font);
        if (help) {
            graphics.drawString(font, text("help"), 17, 36, DISPLAY_TEXT, false);
            drawGuideLine(graphics, 52, "guide_water");
            drawGuideLine(graphics, 72, "guide_upgrade");
            drawGuideLine(graphics, 92, "guide_output");
            return;
        }

        int tint = accent();
        graphics.drawString(font, text("production"), 77, 36, DISPLAY_MUTED, false);
        if (menu.tier() > 0) {
            String tier = "T" + menu.tier();
            int labelX = 172 - font.width(tier);
            graphics.fill(labelX - 4, 33, 176, 46, CHANNEL);
            graphics.drawString(font, tier, labelX, 36, tint, false);
        }
        drawProduction(graphics);
        var flow = menu.flow();
        if (flow != HydroStructure.Flow.RUNNING) {
            graphics.drawWordWrap(font, text("indicator_" + flow.name().toLowerCase(Locale.ROOT)), 77, 74, 98, WARNING);
        } else if (menu.production() == 0) {
            graphics.drawWordWrap(font, Component.translatable("screen.solar_chimney.no_energy_demand"), 77, 74, 98, DISPLAY_MUTED);
        }
        if (!assemble.visible) return;
        if (menu.assembly() == HydroStructure.Assembly.BLOCKED) {
            graphics.drawWordWrap(font, text("build_blocked"), 15, 101, 78, 0xFF733C1E);
        }
        for (int i = 0; i < HydroMenu.MAX_MATERIALS; i++) {
            var stack = menu.material(i);
            if (stack.isEmpty()) continue;
            int x = materialX(i);
            int missing = menu.missing(i);
            graphics.renderItem(stack, x + 3, MATERIAL_Y + 2);
            String count = Integer.toString(missing == 0 ? stack.getCount() : -missing);
            int countX = x + MATERIAL_SIZE - 2 - font.width(count);
            // The dark badge keeps the missing count legible over light item sprites.
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            graphics.fill(countX - 2, 110, x + MATERIAL_SIZE, 120, missing == 0 ? 0xFF485259 : 0xFF7E362A);
            graphics.drawString(font, count, countX, 111, DISPLAY_TEXT, false);
            graphics.pose().popPose();
        }
    }

    private void drawGuideLine(GuiGraphics graphics, int y, String key) {
        graphics.fill(18, y + 2, 22, y + 6, accent());
        graphics.drawWordWrap(font, text(key), 28, y, 143, DISPLAY_MUTED);
    }

    private void drawProduction(GuiGraphics graphics) {
        String amount = numbers.format(menu.production());
        String unit = "FE/t";
        float scale = Math.min(1.55F, (95F - font.width(unit) - 5) / Math.max(1, font.width(amount)));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(77, 52, 0);
        pose.scale(scale, scale, 1);
        graphics.drawString(font, amount, 0, 0, DISPLAY_TEXT, false);
        pose.popPose();
        graphics.drawString(font, unit, 82 + Mth.ceil(font.width(amount) * scale), 57, DISPLAY_MUTED, false);
    }

    private void drawSchematic(GuiGraphics graphics, HydroStructure.Flow flow, float time) {
        boolean running = flow == HydroStructure.Flow.RUNNING;

        // Show the intake, rotor and outlet in a single cross-section.
        graphics.fill(24, 35, 54, 41, STEEL);
        graphics.fill(27, 38, 51, 41, CHANNEL);
        graphics.fill(30, 41, 47, 74, STEEL);
        graphics.fill(35, 41, 42, 74, CHANNEL);
        graphics.fill(23, 76, 62, 82, STEEL);
        graphics.fill(37, 70, 44, 78, CHANNEL);
        graphics.fill(44, 73, 63, 78, CHANNEL);

        if (running) {
            graphics.fill(27, 38, 51, 40, WATER);
            graphics.fill(36, 40, 41, 73, WATER);
            int offset = (int) (time / 2) % 8;
            for (int y = 41 + offset; y < 73; y += 8) graphics.fill(37, y, 39, y + 1, FOAM);
            graphics.fill(38, 72, 43, 77, WATER);
            graphics.fill(43, 74, 63, 77, WATER);
            for (int x = 44 + offset; x < 63; x += 8) graphics.fill(x, 74, x + 1, 75, FOAM);
        }
        drawRunner(graphics, running ? time % 80 * Mth.TWO_PI * 3 / 80 : 0, running ? accent() : STEEL);
        if (flow == HydroStructure.Flow.NO_SOURCE || flow == HydroStructure.Flow.NO_WATER) {
            graphics.fill(38, 31, 40, 33, WARNING);
            graphics.fill(37, 33, 41, 35, WARNING);
        } else if (flow == HydroStructure.Flow.BLOCKED || flow == HydroStructure.Flow.REDSTONE) {
            graphics.fill(53, 46, 63, 55, CHANNEL);
            if (flow == HydroStructure.Flow.BLOCKED) graphics.drawCenteredString(font, "×", 58, 46, WARNING);
            else graphics.fill(56, 48, 60, 53, WARNING);
        }
    }

    private void drawRunner(GuiGraphics graphics, float angle, int color) {
        graphics.fill(30, 57, 48, 71, color);
        graphics.fill(32, 55, 46, 73, color);
        graphics.fill(32, 58, 46, 70, CHANNEL);
        graphics.fill(34, 57, 44, 71, CHANNEL);
        for (int blade = 0; blade < 4; blade++) {
            float bearing = angle + blade * Mth.HALF_PI;
            float dx = Mth.cos(bearing);
            float dy = Mth.sin(bearing);
            for (int radius = 2; radius <= 5; radius++) {
                int x = 39 + Math.round(dx * radius);
                int y = 64 + Math.round(dy * radius);
                graphics.fill(x - 1, y - 1, x + 1, y + 1, color);
            }
        }
        graphics.fill(38, 63, 41, 66, DISPLAY_TEXT);
    }

    private int accent() {
        int color = menu.color();
        return color == 0 ? FOAM : 0xFF000000 | color;
    }

    private static int materialX(int index) {
        return 14 + 26 * index;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    private static final class PanelButton extends Button {
        PanelButton(int x, int y, int width, int height, Component label, OnPress action) {
            super(x, y, width, height, label, action, DEFAULT_NARRATION);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            int fill = active && isHoveredOrFocused() ? 0xFFE5E5E5 : active ? 0xFFD4D4D4 : 0xFFB5B5B5;
            graphics.fill(getX(), getY(), getRight(), getBottom(), fill);
            graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), active ? MUTED : RECESS);
            graphics.fill(getX() + 1, getY() + 1, getRight() - 1, getY() + 2, active ? HIGHLIGHT : PANEL);
            var font = Minecraft.getInstance().font;
            String label = font.plainSubstrByWidth(getMessage().getString(), getWidth() - 6);
            graphics.drawString(font, label, getX() + (getWidth() - font.width(label)) / 2,
                getY() + (getHeight() - font.lineHeight) / 2, active ? TEXT : MUTED, false);
        }
    }
}
