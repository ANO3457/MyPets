package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

/** Three-block serpentine lines; vertical gaps fit the retained 11x11x11 ore sensor. */
final class MiningSurvey {
    private MiningSurvey() { }
    static BlockPos target(BlockPos first, BlockPos second, int index) {
        int minX = Math.min(first.getX(), second.getX()), maxX = Math.max(first.getX(), second.getX());
        int minZ = Math.min(first.getZ(), second.getZ()), maxZ = Math.max(first.getZ(), second.getZ());
        int minY = Math.min(first.getY(), second.getY()), maxY = Math.max(first.getY(), second.getY());
        List<Integer> layers = new ArrayList<>();
        for (int y : new int[] {16, -24, -54}) {
            int bounded = PetCompat.clamp(y, minY, maxY);
            if (!layers.contains(bounded)) layers.add(bounded);
        }
        // Keep the established useful ore layers first, then cover the heights
        // between them and the selected top/bottom rather than leaving 30-block gaps.
        for(int y=minY;y<=maxY;y+=10) if(!layers.contains(y)) layers.add(y);
        if(!layers.contains(maxY)) layers.add(maxY);
        // Adjacent tunnel walls expose the two remaining columns between three-block lines.
        // Complete the whole selected layer before changing depth; snake between row ends.
        int rows = (maxZ - minZ + 2) / 3 + 1;
        if (index < 0 || index >= rows * layers.size() * 5) return null;
        int group = index / 5, layer = group / rows, row = group % rows;
        int z = Math.min(maxZ, minZ + row * 3);
        int step = (row & 1) == 0 ? index % 5 : 4 - index % 5;
        int x = minX + (int)((long)(maxX - minX) * step / 4);
        return new BlockPos(x, layers.get(layer), z);
    }
}
