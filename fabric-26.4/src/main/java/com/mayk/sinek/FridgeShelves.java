package com.mayk.sinek;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** Group identical contents, then fill a separate visible pile for each logical stack. */
final class FridgeShelves {
    record Group(ItemStack item,List<Integer> counts) { }
    static List<Integer> piles(Group group) {
        int total=group.counts().stream().mapToInt(Integer::intValue).sum();
        int limit=Math.max(1,group.item().getMaxStackSize());
        var result=new ArrayList<Integer>();
        while(total>0) {int count=Math.min(limit,total);result.add(count);total-=count;}
        return result;
    }
    static List<Group> groups(Container storage) {
        var groups=new ArrayList<Group>();
        for(int slot=0;slot<storage.getContainerSize();slot++) {
            var stack=storage.getItem(slot);if(stack.isEmpty()) continue;
            Group group=null;
            for(var candidate:groups) if(ItemStack.isSameItemSameComponents(candidate.item(),stack)) {group=candidate;break;}
            if(group==null) {var sample=stack.copy();sample.setCount(1);group=new Group(sample,new ArrayList<>());groups.add(group);}
            group.counts().add(stack.getCount());
        }
        return groups;
    }
}
