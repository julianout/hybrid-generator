package fr.modpack.solarchimney;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

final class EvaporationBasinMenu extends AbstractContainerMenu {
    static final int OUTPUT_X = 148;
    static final int OUTPUT_Y = 56;
    static final int INVENTORY_X = 16;
    static final int INVENTORY_Y = 126;
    private static final int INVENTORY_START = 1;
    private static final int HOTBAR_START = INVENTORY_START + 27;
    private static final int INVENTORY_END = HOTBAR_START + 9;
    private static final int DATA_COUNT = 5;

    private final ContainerData data;
    @Nullable private final EvaporationBasinEntity basin;

    EvaporationBasinMenu(int id, Inventory inventory) { this(id, inventory, null); }

    EvaporationBasinMenu(int id, Inventory inventory, @Nullable EvaporationBasinEntity basin) {
        super(ModContent.EVAPORATION_MENU.get(), id);
        this.basin = basin;
        data = basin == null ? new SimpleContainerData(DATA_COUNT) : serverData(basin);
        addDataSlots(data);
        var output = basin == null ? new ItemStackHandler(1) : basin.output();
        addSlot(new SlotItemHandler(output, 0, OUTPUT_X, OUTPUT_Y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }

            @Override public void setChanged() {
                if (basin != null) basin.setChanged();
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, INVENTORY_X + column * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, INVENTORY_X + column * 18, INVENTORY_Y + 58));
        }
    }

    int amount() { return data.get(0); }
    int progress() { return data.get(1); }
    EvaporationBasinEntity.State state() { return EvaporationBasinEntity.State.VALUES[data.get(2)]; }
    Fluid fluid() { return BuiltInRegistries.FLUID.byId((data.get(3) & 0xFFFF) | ((data.get(4) & 0xFFFF) << 16)); }

    @Override public boolean stillValid(Player player) {
        if (basin == null) return true;
        var pos = basin.getBlockPos();
        return !basin.isRemoved() && basin.getLevel() == player.level()
            && player.level().getBlockEntity(pos) == basin && player.canInteractWithBlock(pos, 4);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var original = stack.copy();
        boolean moved = index == 0 ? moveItemStackTo(stack, INVENTORY_START, INVENTORY_END, true)
            : index < HOTBAR_START ? moveItemStackTo(stack, HOTBAR_START, INVENTORY_END, false)
            : moveItemStackTo(stack, INVENTORY_START, HOTBAR_START, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, stack);
        return original;
    }

    private static ContainerData serverData(EvaporationBasinEntity basin) {
        return new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case 0 -> basin.tank().getFluidAmount();
                    case 1 -> basin.progress();
                    case 2 -> basin.state().ordinal();
                    case 3 -> BuiltInRegistries.FLUID.getId(basin.tank().getFluid().getFluid()) & 0xFFFF;
                    case 4 -> BuiltInRegistries.FLUID.getId(basin.tank().getFluid().getFluid()) >>> 16;
                    default -> 0;
                };
            }

            @Override public void set(int index, int value) {}
            @Override public int getCount() { return DATA_COUNT; }
        };
    }
}
