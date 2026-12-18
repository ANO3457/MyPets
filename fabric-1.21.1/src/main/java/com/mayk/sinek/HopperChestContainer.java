package com.mayk.sinek;

import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Automation accesses the same logical inventory as pets and the player menu. */
final class HopperChestContainer implements WorldlyContainer {
    private final Container storage;
    private final int[] slots;
    HopperChestContainer(Container storage) {
        this.storage = storage;
        slots = java.util.stream.IntStream.range(0, storage.getContainerSize()).toArray();
    }
    @Override public int[] getSlotsForFace(Direction face) { return slots; }
    @Override public boolean canPlaceItemThroughFace(int slot, ItemStack item, Direction face) { return storage.canPlaceItem(slot, item); }
    @Override public boolean canTakeItemThroughFace(int slot, ItemStack item, Direction face) { return true; }
    @Override public int getContainerSize() { return storage.getContainerSize(); }
    @Override public boolean isEmpty() { return storage.isEmpty(); }
    @Override public ItemStack getItem(int slot) { return storage.getItem(slot); }
    @Override public ItemStack removeItem(int slot, int count) { return storage.removeItem(slot, count); }
    @Override public ItemStack removeItemNoUpdate(int slot) { return storage.removeItemNoUpdate(slot); }
    @Override public void setItem(int slot, ItemStack stack) { storage.setItem(slot, stack); }
    @Override public int getMaxStackSize() { return storage.getMaxStackSize(); }
    @Override public void setChanged() { storage.setChanged(); }
    @Override public boolean stillValid(Player player) { return storage.stillValid(player); }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return storage.canPlaceItem(slot, stack); }
    @Override public boolean canTakeItem(Container hopper, int slot, ItemStack stack) { return storage.canTakeItem(hopper, slot, stack); }
    @Override public void clearContent() { storage.clearContent(); }
}
