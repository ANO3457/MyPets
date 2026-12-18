package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/** Sources expose extraction only. Fabric transactions respect mod inventory restrictions. */
final class CourierSourceAccess {
    private final Container container;
    private final Storage<ItemVariant> storage;
    private final List<StorageView<ItemVariant>> views = new ArrayList<>();
    private CourierSourceAccess(Container container, Storage<ItemVariant> storage) {
        this.container = container; this.storage = storage;
        if (storage != null) for (StorageView<ItemVariant> view : storage) views.add(view);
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
        Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, pos, null);
        if (storage == null || !storage.supportsExtraction()) {
            for (Direction side : Direction.values()) {
                storage = ItemStorage.SIDED.find(level, pos, side);
                if (storage != null && storage.supportsExtraction()) break;
            }
        }
        if (storage != null && storage.supportsExtraction()) return new CourierSourceAccess(null, storage);
        return nativeContainer == null ? null : new CourierSourceAccess(nativeContainer, null);
    }
    int size() { return container != null ? container.getContainerSize() : views.size(); }
    ItemStack item(int slot) {
        if (container != null) return container.getItem(slot);
        var view = views.get(slot);
        return view.isResourceBlank() ? ItemStack.EMPTY : view.getResource().toStack((int)Math.min(Integer.MAX_VALUE, view.getAmount()));
    }
    int move(int slot, SimpleContainer cargo, int maximum) {
        ItemStack offered = item(slot).copy();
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
            try (Transaction tx = Transaction.openOuter()) {
                long taken = views.get(slot).extract(ItemVariant.of(offered), amount, tx);
                if (taken <= 0) return 0;
                extracted = offered.copy(); extracted.setCount((int)taken); tx.commit();
            }
        }
        int taken = extracted.getCount();
        // Room was computed on the server thread; no other operation can change cargo in between.
        while (!extracted.isEmpty()) {
            ItemStack batch = extracted.split(Math.min(extracted.getCount(),extracted.getMaxStackSize()));
            ItemStack remainder = cargo.addItem(batch);
            if (!remainder.isEmpty()) throw new IllegalStateException("Courier cargo capacity changed during extraction");
        }
        return taken;
    }
}
