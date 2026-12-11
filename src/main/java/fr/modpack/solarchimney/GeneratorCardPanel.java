package fr.modpack.solarchimney;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

final class GeneratorCardPanel {
    private static final String KEY = "screen.solar_chimney.";
    private static final int PAGE_SIZE = 3;
    private static final int HEIGHT = 24;
    private static final int SLOT_X = 66;
    private static final int SLOT_Y = 4;

    private final GeneratorUpgrades.Menu menu;
    private final int x;
    private final int y;
    private final int width;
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
        this.slotsMoved = slotsMoved;
        previous = Button.builder(Component.literal("‹"), button -> changePage(-1))
            .bounds(left + x + width - 29, top + y + SLOT_Y, 12, 16).build();
        next = Button.builder(Component.literal("›"), button -> changePage(1))
            .bounds(left + x + width - 16, top + y + SLOT_Y, 12, 16).build();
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
            menu.positionUpgradeSlots(positioned, x + SLOT_X, y + SLOT_Y);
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
        graphics.fill(left + x, top + y, left + x + width, top + y + HEIGHT, 0xFFB7B7B7);
        graphics.renderOutline(left + x, top + y, width, HEIGHT, 0xFF888888);
    }

    void labels(GuiGraphics graphics, Font font) {
        labels(graphics, font, 0, 0);
    }

    void labels(GuiGraphics graphics, Font font, int left, int top) {
        if (!visible) return;
        graphics.drawString(font, Component.translatable(KEY + "upgrade"), left + x + 6, top + y + 3, 0xFF202020, false);
        graphics.drawString(font, menu.installedCards() + "/" + menu.maxUpgradeCards(), left + x + 6, top + y + 13, 0xFF444444, false);
    }

    void tooltip(GuiGraphics graphics, Font font, int mouseX, int mouseY, int left, int top) {
        if (!visible || !menu.getCarried().isEmpty() || mouseX < left + x || mouseX >= left + x + SLOT_X - 1
            || mouseY < top + y || mouseY >= top + y + HEIGHT) return;
        var lines = new ArrayList<Component>();
        lines.add(Component.translatable(KEY + "upgrade_limit", menu.installedCards(), menu.maxUpgradeCards()));
        if (menu.upgradeBonusPercent() > 0) lines.add(Component.translatable(KEY + "upgrade_power", menu.upgradeBonusPercent()));
        graphics.renderComponentTooltip(font, lines, mouseX, mouseY);
    }
}
