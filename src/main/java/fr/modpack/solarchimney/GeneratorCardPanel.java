package fr.modpack.solarchimney;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class GeneratorCardPanel {
    private static final String KEY = "screen.solar_chimney.";
    private static final int PAGE_SIZE = 3;

    private final GeneratorUpgrades.Menu menu;
    private final int x;
    private final int y;
    private final int width;
    private final boolean compact;
    private final int height;
    private final int slotX;
    private final int slotY;
    private final Runnable slotsMoved;
    private final Button previous;
    private final Button next;
    private int page;
    private boolean visible;
    private List<Integer> positioned;

    GeneratorCardPanel(GeneratorUpgrades.Menu menu, int left, int top, int x, int y, int width,
                       Consumer<Button> add, Runnable slotsMoved) {
        this.menu = menu;
        this.x = x;
        this.y = y;
        this.width = width;
        compact = width < 130;
        height = compact ? 37 : 24;
        slotX = compact ? 6 : 66;
        slotY = compact ? 17 : 4;
        this.slotsMoved = slotsMoved;
        previous = Button.builder(Component.literal("‹"), button -> changePage(-1))
            .bounds(left + x + width - 29, top + y + slotY, 12, 16).build();
        next = Button.builder(Component.literal("›"), button -> changePage(1))
            .bounds(left + x + width - 16, top + y + slotY, 12, 16).build();
        add.accept(previous);
        add.accept(next);
        update();
    }

    private void changePage(int offset) {
        page += offset;
        update();
    }

    void update() {
        var cards = menu.visibleUpgradeSlots();
        visible = !cards.isEmpty() || menu.bufferedEnergy() > 0;
        int lastPage = Math.max(0, (cards.size() - 1) / PAGE_SIZE);
        page = Math.clamp(page, 0, lastPage);
        int start = page * PAGE_SIZE;
        var view = cards.subList(start, Math.min(start + PAGE_SIZE, cards.size()));
        if (!view.equals(positioned)) {
            positioned = List.copyOf(view);
            slotsMoved.run();
            menu.positionUpgradeSlots(positioned, x + slotX, y + slotY);
        }
        previous.visible = next.visible = lastPage > 0;
        previous.active = page > 0;
        next.active = page < lastPage;
    }

    boolean visible() { return visible; }

    void background(GuiGraphics graphics) {
        background(graphics, 0, 0);
    }

    void background(GuiGraphics graphics, int left, int top) {
        if (!visible) return;
        graphics.fill(left + x, top + y, left + x + width, top + y + height, 0xFFB7B7B7);
        graphics.renderOutline(left + x, top + y, width, height, 0xFF888888);
    }

    void labels(GuiGraphics graphics, Font font) {
        labels(graphics, font, 0, 0);
    }

    void labels(GuiGraphics graphics, Font font, int left, int top) {
        if (!visible) return;
        graphics.drawString(font, Component.translatable(KEY + "upgrade"), left + x + 6, top + y + 3, 0xFF202020, false);
        String count = menu.installedCards() + "/" + menu.maxUpgradeCards();
        boolean excess = menu.installedCards() > menu.maxUpgradeCards();
        graphics.drawString(font, count, left + x + (compact ? width - 6 - font.width(count) : 6),
            top + y + (compact ? 3 : 13), excess ? 0xFFA32712 : 0xFF444444, false);
        for (int column = 0; column < positioned.size(); column++) {
            var stack = menu.upgrades().getStackInSlot(positioned.get(column));
            if (stack.isEmpty() || !excess && menu.upgrades().compatible(stack)) continue;
            int sx = left + x + slotX + 18 * column;
            graphics.fill(sx, top + y + slotY + 17, sx + 16, top + y + slotY + 19, 0xFFA32712);
        }
    }

    boolean inactiveTooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY, int left, int top) {
        if (!visible || !menu.getCarried().isEmpty()) return false;
        int dx = mouseX - left - x - slotX + 1;
        int dy = mouseY - top - y - slotY + 1;
        if (dx < 0 || dy < 0 || dy >= 18 || dx / 18 >= positioned.size()) return false;
        int slot = positioned.get(dx / 18);
        var upgrades = menu.upgrades();
        var stack = upgrades.getStackInSlot(slot);
        if (stack.isEmpty()) return false;
        boolean compatible = upgrades.compatible(stack);
        if (compatible && menu.installedCards() <= menu.maxUpgradeCards()) return false;
        var lines = new ArrayList<Component>();
        lines.add(stack.getHoverName());
        lines.add(Component.translatable(KEY + (compatible ? "upgrade_excess" : "upgrade_inactive")).withStyle(ChatFormatting.RED));
        if (compatible) {
            lines.add(Component.translatable(KEY + "upgrade_applied", upgrades.activeCount(slot), stack.getCount()));
        } else {
            var settings = SolarConfig.settings();
            if (UpgradeCards.effects(stack, settings) == null) {
                lines.add(Component.translatable("tooltip.solar_chimney.upgrade_unknown"));
            } else if (!upgrades.supports(stack)) {
                lines.add(Component.translatable(KEY + "upgrade_unsupported"));
            } else {
                lines.add(Component.translatable("tooltip.solar_chimney.upgrade_minimum_tier", UpgradeCards.minimumTier(stack, settings)));
            }
        }
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
        return true;
    }

    void tooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY, int left, int top) {
        if (!visible || !menu.getCarried().isEmpty() || mouseX < left + x || mouseX >= left + x + (compact ? width : slotX - 1)
            || mouseY < top + y || mouseY >= top + y + (compact ? slotY - 1 : height)) return;
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable(KEY + "upgrade_limit", menu.installedCards(), menu.maxUpgradeCards()));
        if (menu.upgradeBonusPercent() > 0) lines.add(Component.translatable(KEY + "upgrade_power", menu.upgradeBonusPercent()));
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }
}
