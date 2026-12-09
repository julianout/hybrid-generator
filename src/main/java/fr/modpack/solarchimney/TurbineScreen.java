package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

final class TurbineScreen extends AbstractContainerScreen<TurbineMenu> {
    private static final String KEY = "screen.solar_chimney.";
    private static final int PANEL = 0xFF19252B;
    private static final int CARD = 0xFF23333A;
    private static final int FRAME = 0xFFA56543;
    private static final int TEXT = 0xFFF2F2EB;
    private static final int MUTED = 0xFFBAC6C7;
    private static final int ACTIVE = 0xFF9BDEA8;
    private static final int WARM = 0xFFFFC385;
    private NumberFormat numbers;

    TurbineScreen(TurbineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 250;
        imageHeight = 166;
    }

    @Override
    protected void init() {
        super.init();
        var language = minecraft.getLanguageManager().getSelected();
        numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag(language.replace('_', '-')));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, PANEL);
        graphics.renderOutline(x, y, imageWidth, imageHeight, FRAME);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + 3, FRAME);

        graphics.drawString(font, title, x + 12, y + 11, TEXT, false);
        var reason = menu.reason();
        var status = Component.translatable("status.solar_chimney." + reason.name().toLowerCase(Locale.ROOT));
        int statusColor = reason == SolarStructure.Reason.GENERATING ? ACTIVE : WARM;
        graphics.fill(x + 12, y + 26, x + 16, y + 30, statusColor);
        graphics.drawString(font, status, x + 21, y + 24, statusColor, false);

        powerCard(graphics, x + 12, y + 41, KEY + "generation", menu.potential());
        powerCard(graphics, x + 128, y + 41, KEY + "delivered", menu.delivered());

        graphics.drawString(font, Component.translatable(KEY + "structure"), x + 12, y + 83, TEXT, false);
        int diameter = menu.radius() == 0 ? 0 : menu.radius() * 2 + 1;
        line(graphics, 99, Component.translatable(KEY + "shaft", menu.height()));
        line(graphics, 114, Component.translatable(KEY + "canopy", diameter, diameter));
        line(graphics, 129, Component.translatable(KEY + "sunlit", menu.sunlit(), menu.collectors()));
        line(graphics, 144, Component.translatable(KEY + "output",
            Component.translatable("direction.solar_chimney." + menu.output().getName())));
    }

    private void powerCard(GuiGraphics graphics, int x, int y, String label, int energy) {
        graphics.fill(x, y, x + 110, y + 33, CARD);
        graphics.drawString(font, Component.translatable(label), x + 7, y + 6, MUTED, false);
        graphics.drawString(font, Component.translatable(KEY + "fe_per_tick", numbers.format(energy)),
            x + 7, y + 19, energy > 0 ? WARM : TEXT, false);
    }

    private void line(GuiGraphics graphics, int y, Component label) {
        graphics.drawString(font, label, leftPos + 12, topPos + y, MUTED, false);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {}
}
