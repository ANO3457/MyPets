package com.mayk.sinek;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

final class CourierFood {
    static final int SHIPMENT_LIMIT = 64;
    private CourierFood() { }
    static int count(Container storage) {
        int total = 0;
        for (int i = 0; i < storage.getContainerSize(); i++)
            if (FoodSupply.food(storage.getItem(i))) total += storage.getItem(i).getCount();
        return total;
    }
    static boolean acceptsFood(Container basket, Container source) {
        for (int i = 0; i < source.getContainerSize(); i++) {
            ItemStack stack = source.getItem(i);
            if (!FoodSupply.food(stack)) continue;
            for (int slot = 0; slot < basket.getContainerSize(); slot++) {
                ItemStack current = basket.getItem(slot);
                if (basket.canPlaceItem(slot, stack) && (current.isEmpty()
                    || ItemStack.isSameItemSameComponents(current, stack)
                    && current.getCount() < Math.min(current.getMaxStackSize(), basket.getMaxStackSize()))) return true;
            }
        }
        return false;
    }
    /** Choose food the destination can actually accept, not just the first edible depot slot. */
    static int takeShipment(Container depot, Container cargo, Container basket) {
        return takeShipment(depot,cargo,basket,SHIPMENT_LIMIT);
    }
    static int takeShipment(Container depot, Container cargo, Container basket, int maximum) {
        int total=0;
        int slots=Math.min(cargo.getContainerSize(),Math.max(1,maximum/64));
        var shipment=new net.minecraft.world.SimpleContainer(slots);
        for(int i=0;i<slots;i++) shipment.setItem(i,cargo.getItem(i).copy());
        // Plan against a shadow basket so different food stacks cannot claim the same free slot.
        var planned=new net.minecraft.world.SimpleContainer(basket.getContainerSize()) {
            @Override public boolean canPlaceItem(int slot,ItemStack stack) { return basket.canPlaceItem(slot,stack); }
            @Override public int getMaxStackSize() { return basket.getMaxStackSize(); }
        };
        for(int i=0;i<basket.getContainerSize();i++) planned.setItem(i,basket.getItem(i).copy());
        for(int i=0;i<depot.getContainerSize() && total<maximum;i++) {
            ItemStack stack=depot.getItem(i);
            if(!FoodSupply.food(stack)) continue;
            int room=0;
            for(int slot=0;slot<basket.getContainerSize();slot++) {
                if(!basket.canPlaceItem(slot,stack)) continue;
                ItemStack current=planned.getItem(slot);
                int limit=Math.min(stack.getMaxStackSize(),basket.getMaxStackSize());
                if(current.isEmpty()) room+=limit;
                else if(ItemStack.isSameItemSameComponents(current,stack)) room+=Math.max(0,limit-current.getCount());
            }
            if(room<=0) continue;
            ItemStack request=stack.copy(); request.setCount(Math.min(Math.min(stack.getCount(),room),maximum-total));
            ItemStack left=HopperBlockEntity.addItem(depot,shipment,request.copy(),null);
            int taken=request.getCount()-left.getCount();
            if(taken>0) {
                ItemStack reserved=stack.copy();reserved.setCount(taken);
                HopperBlockEntity.addItem(null,planned,reserved,null);
                depot.removeItem(i,taken);depot.setChanged();total+=taken;
            }
        }
        for(int i=0;i<slots;i++) cargo.setItem(i,shipment.getItem(i));
        return total;
    }
    static int move(Container source, Container target, int maximum) {
        int moved = 0;
        for (int i = 0; i < source.getContainerSize() && moved < maximum; i++) {
            ItemStack stack = source.getItem(i);
            if (!FoodSupply.food(stack)) continue;
            ItemStack request = stack.copy();
            request.setCount(Math.min(stack.getCount(), maximum - moved));
            ItemStack left = HopperBlockEntity.addItem(source, target, request.copy(), null);
            int taken = request.getCount() - left.getCount();
            if (taken > 0) { source.removeItem(i, taken); source.setChanged(); moved += taken; }
        }
        return moved;
    }
}
