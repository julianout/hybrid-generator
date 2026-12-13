package fr.modpack.solarchimney;

import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

record ItemPort(IItemHandler inventory, boolean input, Predicate<ItemStack> filter) implements IItemHandler {
    ItemPort(IItemHandler inventory, boolean input) {
        this(inventory, input, stack -> true);
    }

    @Override public int getSlots() { return inventory.getSlots(); }
    @Override public ItemStack getStackInSlot(int slot) { return inventory.getStackInSlot(slot); }
    @Override public int getSlotLimit(int slot) { return inventory.getSlotLimit(slot); }
    @Override public boolean isItemValid(int slot, ItemStack stack) {
        return input && filter.test(stack) && inventory.isItemValid(slot, stack);
    }

    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return input && filter.test(stack) ? inventory.insertItem(slot, stack, simulate) : stack;
    }

    @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return input ? ItemStack.EMPTY : inventory.extractItem(slot, amount, simulate);
    }
}
