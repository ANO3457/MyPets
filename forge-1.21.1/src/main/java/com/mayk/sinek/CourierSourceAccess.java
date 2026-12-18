package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/** Sources expose extraction only. Forge IItemHandler capabilities respect mod inventory restrictions. */
final class CourierSourceAccess {
    private final Container container;
    private final IItemHandler handler;

    private CourierSourceAccess(Container container, IItemHandler handler) {
        this.container = container;
        this.handler = handler;
    }

    static CourierSourceAccess at(ServerLevel level, BlockPos pos) {
        if (pos == null || !level.hasChunkAt(pos)) return null;
        var entity = level.getBlockEntity(pos);
        if (entity != null && !entity.saveWithoutMetadata(level.registryAccess()).getString("Lock").isEmpty()) return null;
        // Loot containers must be opened by the player before a pet may extract their loot.
        if (entity instanceof RandomizableContainerBlockEntity loot && loot.saveWithoutMetadata(level.registryAccess()).contains("LootTable")) return null;
        Container nativeContainer = WorkChestAccess.at(level, pos);
        boolean nativeBlock = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getNamespace().equals("minecraft")
            || level.getBlockState(pos).getBlock() instanceof WorkChestBlock;
        if (nativeBlock && nativeContainer != null) return new CourierSourceAccess(nativeContainer, null);
        IItemHandler itemHandler = entity == null ? null : entity.getCapability(ForgeCapabilities.ITEM_HANDLER, null).orElse(null);
        if (itemHandler == null && entity != null) {
            for (Direction side : Direction.values()) {
                itemHandler = entity == null ? null : entity.getCapability(ForgeCapabilities.ITEM_HANDLER, side).orElse(null);
                if (itemHandler != null && hasExtractable(itemHandler)) break;
            }
        }
        if (itemHandler != null) return new CourierSourceAccess(null, itemHandler);
        return nativeContainer == null ? null : new CourierSourceAccess(nativeContainer, null);
    }

    private static boolean hasExtractable(IItemHandler itemHandler) {
        for (int i = 0; i < itemHandler.getSlots(); i++) {
            if (!itemHandler.getStackInSlot(i).isEmpty() && !itemHandler.extractItem(i, 1, true).isEmpty()) return true;
        }
        return false;
    }

    int size() { return container != null ? container.getContainerSize() : handler.getSlots(); }

    ItemStack item(int slot) {
        return container != null ? container.getItem(slot) : handler.getStackInSlot(slot);
    }

    int move(int slot, SimpleContainer cargo, int maximum) {
        ItemStack offered = item(slot).copy();
        if (offered.isEmpty()) return 0;
        int room = 0;
        for (int i = 0; i < cargo.getContainerSize(); i++) {
            ItemStack current = cargo.getItem(i);
            int cap = Math.min(offered.getMaxStackSize(), cargo.getMaxStackSize());
            if (current.isEmpty()) room += cap;
            else if (ItemStack.isSameItemSameComponents(current, offered)) room += Math.max(0, cap - current.getCount());
        }
        int amount = Math.min(Math.min(maximum, offered.getCount()), room);
        if (amount <= 0) return 0;
        ItemStack extracted;
        if (container != null) {
            if (!container.canTakeItem(cargo, slot, offered)) return 0;
            extracted = container.removeItem(slot, amount);
            container.setChanged();
        } else {
            extracted = handler.extractItem(slot, amount, false);
            if (extracted.isEmpty()) return 0;
        }
        int taken = extracted.getCount();
        // Room was computed on the server thread; no other operation can change cargo in between.
        while (!extracted.isEmpty()) {
            ItemStack batch = extracted.split(Math.min(extracted.getCount(), extracted.getMaxStackSize()));
            ItemStack remainder = cargo.addItem(batch);
            if (!remainder.isEmpty()) throw new IllegalStateException("Courier cargo capacity changed during extraction");
        }
        return taken;
    }
}
