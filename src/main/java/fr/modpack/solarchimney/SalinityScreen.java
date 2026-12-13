package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;

final class SalinityScreen extends AbstractContainerScreen<SalinityMenu> {
    private static final String KEY = "screen.solar_chimney.brine.";
    private static final int FRAME = 0xFF242424;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int RECESS = 0xFF888888;
    private static final int HIGHLIGHT = 0xFFF2F2F2;
    private static final int TEXT = 0xFF202020;
    private static final int DASH = 0xFF242F34;
    private static final int RAIL = 0xFF49575C;
    private static final int TROUGH = 0xFF182126;
    private static final int WATER = 0xFF418EB4;
    private static final int WATER_HIGHLIGHT = 0xFF9BDDFA;
    private static final int BRINE = 0xFFAB7645;
    private static final int BRINE_HIGHLIGHT = 0xFFF9C17A;
    private static final int GAUGE_TOP = 53;
    private static final int GAUGE_BOTTOM = 94;
    private static final int WATER_X = 20;
    private static final int BRINE_X = 164;
    private static final int GAUGE_WIDTH = 12;

    private NumberFormat numbers;
    private boolean help;
    private GeneratorCardPanel cards;
    private int flowTicks;
    private float oldWater;
    private float water;
    private float oldBrine;
    private float brine;
    private float oldCharge;
    private float charge;

    SalinityScreen(SalinityMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 192;
        imageHeight = 240;
        inventoryLabelX = SalinityMenu.INVENTORY_X - 1;
        inventoryLabelY = SalinityMenu.INVENTORY_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        var language = minecraft.getLanguageManager().getSelected();
        numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag(language.replace('_', '-')));
        cards = new GeneratorCardPanel(menu, leftPos, topPos, 12, 124, 168, this::addRenderableWidget, () -> {
            quickCraftSlots.clear();
            isQuickCrafting = false;
        });
        oldWater = water = fraction(menu.water(), menu.waterCapacity());
        oldBrine = brine = fraction(menu.brine(), SalinityEntity.CAPACITY);
        oldCharge = charge = fraction(menu.charge(), menu.maxCharge());
        addRenderableWidget(Button.builder(Component.literal("?"), button -> help = !help)
            .bounds(leftPos + 164, topPos + 7, 16, 15).tooltip(Tooltip.create(text("help"))).build());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        cards.update();
        oldWater = water;
        oldBrine = brine;
        oldCharge = charge;
        water += (fraction(menu.water(), menu.waterCapacity()) - water) * .32F;
        brine += (fraction(menu.brine(), SalinityEntity.CAPACITY) - brine) * .32F;
        charge += (fraction(menu.charge(), menu.maxCharge()) - charge) * .32F;
        if (menu.status() == SalinityEntity.Status.RUNNING) flowTicks = (flowTicks + 1) % 70;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!cards.inactiveTooltip(graphics, font, mouseX, mouseY, leftPos, topPos)) renderTooltip(graphics, mouseX, mouseY);
        cards.tooltip(graphics, font, mouseX, mouseY, leftPos, topPos);
        int x = mouseX - leftPos;
        int y = mouseY - topPos;
        if (help) return;
        if (y >= 30 && y < 46 && x >= 14 && x < 178) {
            graphics.renderTooltip(font, Component.translatable("screen.solar_chimney.max_production", numbers.format(menu.potential())),
                mouseX, mouseY);
        } else if (y >= GAUGE_TOP && y <= GAUGE_BOTTOM && x >= WATER_X - 2 && x < WATER_X + GAUGE_WIDTH + 2) {
            graphics.renderTooltip(font, text("water", numbers.format(menu.water()), numbers.format(menu.waterCapacity())), mouseX, mouseY);
        } else if (y >= GAUGE_TOP && y <= GAUGE_BOTTOM && x >= BRINE_X - 1 && x < BRINE_X + GAUGE_WIDTH + 2) {
            graphics.renderTooltip(font, text("brine", numbers.format(menu.brine()), numbers.format(SalinityEntity.CAPACITY)), mouseX, mouseY);
        } else if (x >= SalinityMenu.SALT_X && x < SalinityMenu.SALT_X + 16
            && (y >= 82 && y <= 87 || y >= SalinityMenu.INPUT_Y && y < 81 && !menu.getSlot(0).hasItem())) {
            graphics.renderTooltip(font, text("salt", numbers.format(menu.charge()), numbers.format(menu.maxCharge())), mouseX, mouseY);
        } else if (x >= SalinityMenu.MEMBRANE_X && x < SalinityMenu.MEMBRANE_X + 16
            && y >= SalinityMenu.INPUT_Y && y < 81 && !menu.getSlot(1).hasItem()) {
            graphics.renderTooltip(font, text("membrane"), mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.pose().pushPose();
        graphics.pose().translate(leftPos, topPos, 0);
        graphics.fill(0, 0, imageWidth, imageHeight, FRAME);
        graphics.fill(2, 2, imageWidth - 2, imageHeight - 2, PANEL);
        graphics.hLine(2, imageWidth - 3, 2, HIGHLIGHT);
        graphics.hLine(2, imageWidth - 3, imageHeight - 3, RECESS);
        graphics.fill(11, 27, 181, 117, FRAME);
        graphics.fill(12, 28, 180, 116, DASH);
        graphics.hLine(16, 175, 45, RAIL);
        if (!help) renderChamber(graphics, partialTick, menu.status() == SalinityEntity.Status.RUNNING);
        cards.background(graphics);
        for (var slot : menu.slots) {
            if (!slot.isActive()) continue;
            if (slot.y == SalinityMenu.INPUT_Y) {
                boolean salt = slot.x == SalinityMenu.SALT_X;
                int accent = salt ? BRINE : (0xFF000000 | menu.color());
                graphics.fill(slot.x - 2, slot.y - 2, slot.x + 18, slot.y + 18, accent);
                graphics.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, FRAME);
                graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, TROUGH);
                if (!slot.hasItem()) {
                    if (salt) renderCrystal(graphics, slot.x + 8, slot.y + 8);
                    else renderMembrane(graphics, slot.x + 8, slot.y + 8);
                }
            } else {
                graphics.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, HIGHLIGHT);
                graphics.fill(slot.x - 1, slot.y - 1, slot.x + 16, slot.y + 16, RECESS);
            }
        }
        graphics.pose().popPose();
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 13, 11, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
        cards.labels(graphics, font);
        var status = menu.status();
        int outputColor = status == SalinityEntity.Status.RUNNING ? WATER_HIGHLIGHT : 0xFFB7C7CA;
        var output = text("output", numbers.format(menu.production()));
        graphics.drawString(font, output, 18, 33, outputColor, false);
        if (menu.tier() > 0) {
            var tier = "T" + menu.tier();
            graphics.drawString(font, tier, 175 - font.width(tier), 33, 0xFF000000 | menu.color(), false);
        }
        if (help) {
            graphics.drawWordWrap(font, text("instructions"), 18, 51, 101, HIGHLIGHT);
        } else if (status != SalinityEntity.Status.RUNNING) {
            var hint = text(status.name().toLowerCase(Locale.ROOT));
            graphics.drawString(font, hint, (imageWidth - font.width(hint)) / 2, 105, BRINE_HIGHLIGHT, false);
        }
    }

    private void renderChamber(GuiGraphics graphics, float partialTick, boolean running) {
        int phase = running ? (int) ((flowTicks + partialTick) * 2) : 0;
        boolean waterAvailable = menu.water() > 0;
        boolean brineAvailable = menu.brine() > 0;
        pipe(graphics, 32, 63, 80, WATER, WATER_HIGHLIGHT, waterAvailable, running, phase, false);
        pipe(graphics, 112, 91, 164, BRINE, BRINE_HIGHLIGHT, brineAvailable, running, phase, false);
        gauge(graphics, WATER_X, smooth(oldWater, water, partialTick), WATER, WATER_HIGHLIGHT);
        gauge(graphics, BRINE_X, smooth(oldBrine, brine, partialTick), BRINE, BRINE_HIGHLIGHT);
        int saltX = SalinityMenu.SALT_X;
        graphics.fill(saltX - 1, 84, saltX + 17, 88, TROUGH);
        graphics.fill(saltX, 85, saltX + Math.round(16 * smooth(oldCharge, charge, partialTick)), 87, BRINE_HIGHLIGHT);

        graphics.fill(76, 51, 117, 99, FRAME);
        graphics.fill(77, 52, 116, 98, RAIL);
        graphics.fill(79, 56, 114, 94, TROUGH);
        graphics.fill(81, 57, 112, 61, 0xFF536267);
        graphics.fill(81, 89, 112, 93, 0xFF536267);
        float filterPhase = (flowTicks + partialTick) * Mth.TWO_PI / 35F;
        for (int x = 83; x <= 107; x += 6) {
            float pulse = .5F + .5F * Mth.sin(filterPhase - (x - 83) * .12F);
            int color = running ? FastColor.ARGB32.lerp(pulse * .55F, 0xFFB4BEB5, 0xFF000000 | menu.color()) : 0xFFB4BEB5;
            graphics.fill(x, 58, x + 3, 92, 0xFF697675);
            graphics.fill(x, 59, x + 1, 91, color);
        }
        for (int y = 63; y < 91; y += 6) {
            graphics.fill(84, y, 109, y + 1, 0xFF54625F);
        }
    }

    private static void pipe(GuiGraphics graphics, int left, int y, int right, int base, int highlight, boolean available,
                             boolean running, int phase, boolean reverse) {
        graphics.fill(left, y - 2, right, y + 6, TROUGH);
        graphics.hLine(left, right - 1, y - 2, RAIL);
        graphics.hLine(left, right - 1, y + 5, RAIL);
        if (available) graphics.fill(left, y, right, y + 4, base);
        if (!running) return;
        int offset = Math.floorMod(reverse ? -phase : phase, 14);
        for (int start = left + offset - 14; start < right; start += 14) {
            int from = Math.max(left, start);
            int to = Math.min(right, start + 5);
            if (to > from) graphics.fill(from, y + 1, to, y + 3, highlight);
        }
    }

    private static void gauge(GuiGraphics graphics, int x, float fraction, int base, int highlight) {
        graphics.fill(x - 1, GAUGE_TOP - 1, x + GAUGE_WIDTH + 1, GAUGE_BOTTOM + 1, RAIL);
        graphics.fill(x, GAUGE_TOP, x + GAUGE_WIDTH, GAUGE_BOTTOM, TROUGH);
        int height = Math.round(fraction * (GAUGE_BOTTOM - GAUGE_TOP - 2));
        if (height > 0) {
            int surface = GAUGE_BOTTOM - 1 - height;
            graphics.fill(x + 1, surface, x + GAUGE_WIDTH - 1, GAUGE_BOTTOM - 1, base);
            graphics.hLine(x + 1, x + GAUGE_WIDTH - 2, surface, highlight);
        }
        for (int mark = 0; mark < 4; mark++) {
            graphics.hLine(x + GAUGE_WIDTH - 4, x + GAUGE_WIDTH - 2, GAUGE_TOP + 6 + mark * 9, 0xFFC2CFCD);
        }
    }

    private static void renderCrystal(GuiGraphics graphics, int x, int y) {
        int darkAmber = 0xFF765F46;
        graphics.fill(x - 1, y - 4, x + 1, y + 4, darkAmber);
        graphics.fill(x - 3, y - 2, x + 3, y + 2, darkAmber);
        graphics.fill(x - 1, y - 2, x, y + 1, BRINE);
    }

    private static void renderMembrane(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 4, y - 5, x + 4, y + 5, RAIL);
        graphics.fill(x - 3, y - 4, x + 3, y + 4, TROUGH);
        for (int rib = -2; rib <= 2; rib += 2) {
            graphics.fill(x + rib, y - 3, x + rib + 1, y + 3, 0xFF6D888F);
        }
    }

    private static float smooth(float oldValue, float value, float partialTick) {
        return oldValue + (value - oldValue) * partialTick;
    }

    private static float fraction(int value, int capacity) {
        return capacity <= 0 ? 0F : Math.clamp((float) value / capacity, 0F, 1F);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }
}
