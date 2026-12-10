package fr.modpack.solarchimney;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

final class EvaporationBasinScreen extends AbstractContainerScreen<EvaporationBasinMenu> {
    private static final int FRAME = 0xFF242424;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int RECESS = 0xFF888888;
    private static final int HIGHLIGHT = 0xFFF2F2F2;
    private static final int DISPLAY = 0xFF29343C;
    private static final int TEXT = 0xFF202020;
    private static final int COPPER = 0xFFE0A16B;
    private static final int BRINE = 0xFF5C9CA9;
    private NumberFormat numbers;
    private boolean help;

    EvaporationBasinScreen(EvaporationBasinMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 192;
        imageHeight = 204;
        inventoryLabelX = EvaporationBasinMenu.INVENTORY_X - 1;
        inventoryLabelY = EvaporationBasinMenu.INVENTORY_Y - 11;
    }

    @Override protected void init() {
        super.init();
        numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag(minecraft.getLanguageManager().getSelected().replace('_', '-')));
        addRenderableWidget(Button.builder(Component.literal("?"), button -> help = !help)
            .bounds(leftPos + 160, topPos + 7, 17, 15).tooltip(Tooltip.create(text("help"))).build());
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float tick) {
        super.render(graphics, mouseX, mouseY, tick);
        renderTooltip(graphics, mouseX, mouseY);
        if (help || !menu.getCarried().isEmpty()) return;
        if (isHovering(14, 30, 50, 62, mouseX, mouseY)) {
            var fluid = menu.fluid();
            var name = fluid == Fluids.EMPTY ? text("liquid") : fluid.getFluidType().getDescription();
            graphics.renderComponentTooltip(font,
                List.of(name, text("volume", numbers.format(menu.amount()), numbers.format(EvaporationBasinEntity.CAPACITY)),
                    text("fluid_input")), mouseX, mouseY);
        } else if (isHovering(68, 32, 63, 54, mouseX, mouseY)) {
            graphics.renderTooltip(font, text("per_crystal", numbers.format(EvaporationBasinEntity.PER_CRYSTAL)), mouseX, mouseY);
        } else if (isHovering(136, 30, 41, 58, mouseX, mouseY) && (!menu.getSlot(0).hasItem()
            || !isHovering(EvaporationBasinMenu.OUTPUT_X, EvaporationBasinMenu.OUTPUT_Y, 16, 16, mouseX, mouseY))) {
            graphics.renderTooltip(font, text("salt_output"), mouseX, mouseY);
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
        graphics.fill(12, 26, 180, 95, FRAME);
        graphics.fill(13, 27, 179, 94, DISPLAY);
        graphics.vLine(132, 31, 89, RECESS);
        if (!help) {
            graphics.vLine(65, 31, 89, RECESS);
            graphics.fill(28, 44, 49, 80, RECESS);
            graphics.fill(29, 45, 48, 79, FRAME);
            int fill = menu.amount() * 32 / EvaporationBasinEntity.CAPACITY;
            if (fill > 0) {
                int tint = IClientFluidTypeExtensions.of(menu.fluid().getFluidType()).getTintColor();
                int color = tint == -1 ? BRINE : 0xFF000000 | tint;
                graphics.fill(30, 78 - fill, 47, 78, color);
                graphics.hLine(30, 46, 78 - fill, color | 0x00303030);
            }
            for (int mark = 0; mark < 3; mark++) graphics.hLine(43, 46, 53 + mark * 8, HIGHLIGHT);
            graphics.fill(75, 56, 125, 68, RECESS);
            graphics.fill(76, 57, 124, 67, FRAME);
            int progressWidth = menu.progress() * 46 / EvaporationBasinEntity.PER_CRYSTAL;
            if (progressWidth > 0) graphics.fill(77, 58, 77 + progressWidth, 66, COPPER);
        }
        for (var slot : menu.slots) {
            graphics.fill(slot.x - 1, slot.y - 1, slot.x + 17, slot.y + 17, HIGHLIGHT);
            graphics.fill(slot.x - 1, slot.y - 1, slot.x + 16, slot.y + 16, RECESS);
        }
        pose.popPose();
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, 13, 11, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
        center(graphics, text("salt"), 156, 33, HIGHLIGHT);
        if (help) {
            graphics.drawWordWrap(font, text("guide"), 18, 33, 108, HIGHLIGHT);
        } else {
            center(graphics, text("liquid"), 39, 33, HIGHLIGHT);
            center(graphics, text("amount", numbers.format(menu.amount())), 39, 83, HIGHLIGHT);
            center(graphics, text("progress"), 99, 33, HIGHLIGHT);
            center(graphics, text("percent", menu.progress() * 100 / EvaporationBasinEntity.PER_CRYSTAL), 99, 74, HIGHLIGHT);
        }
        center(graphics, menu.state().label(), imageWidth / 2, 101, TEXT);
    }

    private void center(GuiGraphics graphics, Component label, int x, int y, int color) {
        graphics.drawString(font, label, x - font.width(label) / 2, y, color, false);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("screen.solar_chimney.basin." + key, args);
    }
}
