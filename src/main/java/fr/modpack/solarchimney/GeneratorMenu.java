package fr.modpack.solarchimney;

import java.util.List;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

abstract class GeneratorMenu extends AbstractContainerMenu implements GeneratorUpgrades.Menu {
    static final int INVENTORY_X = 16;
    static final int INVENTORY_Y = 162;
    private static final int MAIN_SLOTS = 27;
    private static final int PLAYER_SLOTS = 36;
    private GeneratorUpgrades upgrades;
    private int inventoryStart;
    private int upgradeStart;

    GeneratorMenu(MenuType<?> type, int id) {
        super(type, id);
    }

    protected final void addInventory(Inventory inventory, @Nullable GeneratorUpgrades installed) {
        upgrades = installed == null ? new GeneratorUpgrades(GeneratorUpgrades.Support.PRODUCTION,
            this::maxUpgradeCards, this::activeCards, this::tier, () -> {}) : installed;
        inventoryStart = slots.size();
        for (int index = 0; index < PLAYER_SLOTS; index++) {
            addSlot(inventorySlot(inventory, index, INVENTORY_X, INVENTORY_Y));
        }
        upgradeStart = slots.size();
        for (int index = 0; index < UpgradeCards.SLOT_COUNT; index++) {
            int position = installed == null ? -10_000 : 0;
            addSlot(upgradeSlot(index, position, position));
        }
    }

    abstract int tier();
    abstract int activeCards();

    private static Slot inventorySlot(Inventory inventory, int index, int left, int top) {
        boolean hotbar = index >= MAIN_SLOTS;
        int playerSlot = hotbar ? index - MAIN_SLOTS : index + 9;
        return new Slot(inventory, playerSlot, left + index % 9 * 18, top + (hotbar ? 58 : index / 9 * 18));
    }

    final void positionInventory(int left, int top) {
        var inventory = (Inventory) slots.get(inventoryStart).container;
        for (int index = 0; index < PLAYER_SLOTS; index++) {
            var slot = inventorySlot(inventory, index, left, top);
            slot.index = inventoryStart + index;
            slots.set(slot.index, slot);
        }
    }

    @Override public final GeneratorUpgrades upgrades() { return upgrades; }
    @Override public final int installedCards() { return upgrades.total(); }
    @Override public final List<Integer> visibleUpgradeSlots() { return upgrades.visibleSlots(activeCards()); }

    @Override
    public final void positionUpgradeSlots(List<Integer> page, int left, int top) {
        for (int index = 0; index < UpgradeCards.SLOT_COUNT; index++) {
            int column = page.indexOf(index);
            var slot = upgradeSlot(index, column < 0 ? -10_000 : left + 18 * column, column < 0 ? -10_000 : top);
            slot.index = upgradeStart + index;
            slots.set(slot.index, slot);
        }
    }

    private Slot upgradeSlot(int index, int x, int y) {
        return new SlotItemHandler(upgrades, index, x, y) {
            @Override
            public boolean isActive() { return x >= 0; }

            @Override
            public void setChanged() { upgrades.setStackInSlot(index, getItem()); }
        };
    }

    protected int machineInput(ItemStack stack) { return -1; }

    @Override
    public final ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved;
        if (index < inventoryStart || index >= upgradeStart) {
            moved = moveItemStackTo(stack, inventoryStart, upgradeStart, true);
        } else if (stack.is(ModContent.UPGRADE_CARD.get())) {
            moved = upgrades.moveIn(stack, activeCards());
        } else {
            int input = machineInput(stack);
            int hotbar = inventoryStart + MAIN_SLOTS;
            if (input >= 0) moved = moveItemStackTo(stack, input, input + 1, false);
            else if (index < hotbar) moved = moveItemStackTo(stack, hotbar, upgradeStart, false);
            else moved = moveItemStackTo(stack, inventoryStart, hotbar, false);
        }
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    protected static int powerCardSlots() {
        return GeneratorUpgrades.activeSlots(SolarConfig.settings(), GeneratorUpgrades.Support.PRODUCTION);
    }
}
