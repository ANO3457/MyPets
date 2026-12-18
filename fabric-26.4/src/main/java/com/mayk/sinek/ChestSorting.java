package com.mayk.sinek;

import java.util.ArrayList;
import java.util.Comparator;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** Server-thread operation on real storage; merges only identical items and NBT. */
final class ChestSorting {
    static boolean sort(Container storage) {
        var packed=new ArrayList<ItemStack>();
        for(int slot=0;slot<storage.getContainerSize();slot++) {
            var remaining=storage.getItem(slot).copy();
            if(remaining.isEmpty()) continue;
            int limit=Math.min(storage.getMaxStackSize(),remaining.getMaxStackSize());
            if(limit<1) return false;
            for(var stack:packed) {
                if(!ItemStack.isSameItemSameComponents(stack,remaining)) continue;
                int moved=Math.min(limit-stack.getCount(),remaining.getCount());
                if(moved>0) {stack.grow(moved);remaining.shrink(moved);}
                if(remaining.isEmpty()) break;
            }
            while(!remaining.isEmpty()) {
                int moved=Math.min(limit,remaining.getCount());packed.add(remaining.copyWithCount(moved));remaining.shrink(moved);
            }
        }
        if(packed.size()>storage.getContainerSize()) return false;
        packed.sort(Comparator.comparingInt(ChestSorting::group).thenComparing(ChestSorting::family)
            .thenComparing(stack->BuiltInRegistries.ITEM.getKey(stack.getItem()).toString())
            .thenComparing(stack->stack.getComponentsPatch().toString()));
        for(int slot=0;slot<storage.getContainerSize();slot++) {
            var stack=slot<packed.size()?packed.get(slot):ItemStack.EMPTY;
            if(!stack.isEmpty() && !storage.canPlaceItem(slot,stack)) return false;
        }
        for(int slot=0;slot<storage.getContainerSize();slot++) storage.setItem(slot,slot<packed.size()?packed.get(slot):ItemStack.EMPTY);
        storage.setChanged();return true;
    }
    private static int group(ItemStack stack) {
        String path=BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if(stack.is(ItemTags.LOGS) || stack.is(ItemTags.PLANKS)) return 0;
        if(stack.is(ItemTags.SAPLINGS)) return 1;
        if(stack.is(ItemTags.LEAVES)) return 2;
        if(stack.is(net.minecraft.tags.BlockItemTags.FLOWERS.item())) return 3;
        if(path.contains("seed")) return 4;
        if(FoodSupply.food(stack)) return 5;
        if(path.contains("ore") || path.startsWith("raw_") || path.endsWith("_ingot") || path.endsWith("_nugget")) return 6;
        if(stack.isDamageableItem()) return 7;
        return 8;
    }
    private static String family(ItemStack stack) {
        var id=BuiltInRegistries.ITEM.getKey(stack.getItem());String path=id.getPath();
        if(group(stack)<=3) for(String suffix:new String[]{"_log","_wood","_stem","_hyphae","_planks","_sapling","_leaves"})
            if(path.endsWith(suffix)) return id.getNamespace()+":"+path.substring(0,path.length()-suffix.length());
        return id.toString();
    }
}
