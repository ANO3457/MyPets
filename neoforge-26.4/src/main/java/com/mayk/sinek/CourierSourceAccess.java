package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

/** Sources expose extraction only. NeoForge transfer handlers respect mod inventory restrictions. */
final class CourierSourceAccess {
    private final Container container;
    private final ResourceHandler<ItemResource> handler;

    private CourierSourceAccess(Container container, ResourceHandler<ItemResource> handler) {
        this.container = container;
        this.handler = handler;
    }

    static CourierSourceAccess at(ServerLevel level, BlockPos pos) {
        if (pos == null || !level.hasChunkAt(pos)) return null;
        var entity = level.getBlockEntity(pos);
        if (entity != null && !entity.saveWithoutMetadata(level.registryAccess()).getStringOr("Lock", "").isEmpty()) return null;
        // Loot containers must be opened by the player before a pet may extract their loot.
        if (entity instanceof RandomizableContainerBlockEntity loot && loot.saveWithoutMetadata(level.registryAccess()).contains("LootTable")) return null;
        Container nativeContainer = WorkChestAccess.at(level, pos);
        boolean nativeBlock = BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getNamespace().equals("minecraft")
            || level.getBlockState(pos).getBlock() instanceof WorkChestBlock;
        if (nativeBlock && nativeContainer != null) return new CourierSourceAccess(nativeContainer, null);
        ResourceHandler<ItemResource> itemHandler = level.getCapability(Capabilities.Item.BLOCK, pos, null);
        if (itemHandler == null && entity != null) {
            for (Direction side : Direction.values()) {
                itemHandler = level.getCapability(Capabilities.Item.BLOCK, pos, side);
                if (itemHandler != null && hasExtractable(itemHandler)) break;
            }
        }
        if (itemHandler != null) return new CourierSourceAccess(null, itemHandler);
        return nativeContainer == null ? null : new CourierSourceAccess(nativeContainer, null);
    }

    private static boolean hasExtractable(ResourceHandler<ItemResource> itemHandler) {
        for (int i = 0; i < itemHandler.size(); i++) {
            var resource = itemHandler.getResource(i);
            if (resource.isEmpty()) continue;
            // Simulated extraction: the transaction is closed without commit, so nothing moves.
            try (var tx = Transaction.openRoot()) {
                if (itemHandler.extract(i, resource, 1, tx) > 0) return true;
            }
        }
        return false;
    }

    int size() { return container != null ? container.getContainerSize() : handler.size(); }

    ItemStack item(int slot) {
        if (container != null) return container.getItem(slot);
        var resource = handler.getResource(slot);
        return resource.isEmpty() ? ItemStack.EMPTY : resource.toStack(handler.getAmountAsInt(slot));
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
            try (var tx = Transaction.openRoot()) {
                int moved = handler.extract(slot, ItemResource.of(offered), amount, tx);
                if (moved <= 0) return 0;
                extracted = offered.copyWithCount(moved);
                tx.commit();
            }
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
