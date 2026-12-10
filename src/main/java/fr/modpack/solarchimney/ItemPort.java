package fr.modpack.solarchimney;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

record ItemPort(IItemHandler inventory, boolean input) implements IItemHandler {
    @Override public int getSlots() { return inventory.getSlots(); }
    @Override public ItemStack getStackInSlot(int slot) { return inventory.getStackInSlot(slot); }
    @Override public int getSlotLimit(int slot) { return inventory.getSlotLimit(slot); }
    @Override public boolean isItemValid(int slot, ItemStack stack) { return input && inventory.isItemValid(slot, stack); }

    @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        return input ? inventory.insertItem(slot, stack, simulate) : stack;
    }

    @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return input ? ItemStack.EMPTY : inventory.extractItem(slot, amount, simulate);
    }
}
