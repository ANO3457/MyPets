package com.mayk.sinek;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** A 54-slot view of real storage. Pages share the original stacks, never copies. */
final class DepotPageContainer implements Container {
    static final int PAGE_SIZE = 54;
    private final Container storage;
    private int page;

    DepotPageContainer(Container storage) { this.storage = storage; }
    Container storage() {return storage;}
    boolean uses(Container container) {return storage==container || storage instanceof net.minecraft.world.CompoundContainer pair && pair.contains(container);}
    int pages() { return Math.max(1, (storage.getContainerSize() + PAGE_SIZE - 1) / PAGE_SIZE); }
    int page() { return page; }
    void page(int value) { page = Math.max(0, Math.min(value, pages() - 1)); }
    private int index(int slot) { return page * PAGE_SIZE + slot; }
    private boolean valid(int slot) { return slot >= 0 && slot < PAGE_SIZE && index(slot) < storage.getContainerSize(); }

    @Override public int getContainerSize() { return PAGE_SIZE; }
    @Override public boolean isEmpty() {
        for (int i = 0; i < PAGE_SIZE; i++) if (!getItem(i).isEmpty()) return false;
        return true;
    }
    @Override public ItemStack getItem(int slot) { return valid(slot) ? storage.getItem(index(slot)) : ItemStack.EMPTY; }
    @Override public ItemStack removeItem(int slot, int count) { return valid(slot) ? storage.removeItem(index(slot), count) : ItemStack.EMPTY; }
    @Override public ItemStack removeItemNoUpdate(int slot) { return valid(slot) ? storage.removeItemNoUpdate(index(slot)) : ItemStack.EMPTY; }
    @Override public void setItem(int slot, ItemStack stack) { if (valid(slot)) storage.setItem(index(slot), stack); }
    @Override public int getMaxStackSize() { return storage.getMaxStackSize(); }
    @Override public void setChanged() { storage.setChanged(); }
    @Override public boolean stillValid(Player player) { return storage.stillValid(player); }
    @Override public void startOpen(net.minecraft.world.entity.ContainerUser user) { storage.startOpen(user); }
    @Override public void stopOpen(net.minecraft.world.entity.ContainerUser user) { storage.stopOpen(user); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return valid(slot) && storage.canPlaceItem(index(slot), stack); }
    @Override public void clearContent() {
        for (int i = 0; i < PAGE_SIZE; i++) if (valid(i)) storage.setItem(index(i), ItemStack.EMPTY);
        setChanged();
    }
}
