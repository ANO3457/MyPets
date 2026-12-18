package com.mayk.sinek;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** First nine slots are ingredients; last nine hold finished bottles. Both are saved with pet cargo. */
final class AlchemyBatch {
    static final int BOTTLE_COST=160;
    private AlchemyBatch() { }
    static int ingredientSlot(Container cargo) {
        for (int i = 0; i < 9; i++) if (!cargo.getItem(i).isEmpty()) return i;
        return -1;
    }
    static boolean hasOutput(Container cargo) {
        for (int i = 9; i < 18; i++) if (!cargo.getItem(i).isEmpty()) return true;
        return false;
    }
    static boolean storeBottle(Container cargo) {
        for (int i = 9; i < 18; i++) {
            ItemStack stack = cargo.getItem(i);
            if (stack.isEmpty()) { cargo.setItem(i, new ItemStack(Items.EXPERIENCE_BOTTLE)); return true; }
            if (stack.is(Items.EXPERIENCE_BOTTLE) && stack.getComponentsPatch().isEmpty() && stack.getCount() < stack.getMaxStackSize()) {
                stack.grow(1); cargo.setChanged(); return true;
            }
        }
        return false;
    }
    static boolean outputFull(Container cargo) {
        for (int i = 9; i < 18; i++) {
            ItemStack stack = cargo.getItem(i);
            if (stack.isEmpty() || (stack.is(Items.EXPERIENCE_BOTTLE) && stack.getComponentsPatch().isEmpty()
                && stack.getCount() < stack.getMaxStackSize())) return false;
        }
        return true;
    }
    static int takeRow(Container source, Container cargo) {
        if (ingredientSlot(cargo) >= 0 || hasOutput(cargo)) return 0;
        int first = -1;
        for (int i = 0; i < source.getContainerSize(); i++) if (!source.getItem(i).isEmpty()) { first = i; break; }
        if (first < 0) return 0;
        int rowStart = first / 9 * 9, taken = 0;
        for (int i = rowStart; i < Math.min(rowStart + 9, source.getContainerSize()); i++) {
            ItemStack stack = source.removeItem(i, source.getItem(i).getCount());
            if (!stack.isEmpty()) { cargo.setItem(i - rowStart, stack); taken += stack.getCount(); }
        }
        source.setChanged();
        return taken;
    }
}
