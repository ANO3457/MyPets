package com.mayk.sinek;

import java.util.Comparator;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** The worker gathers at most one stored stack of each seed type; existing player stock is preserved. */
final class WoodStock {
    static int room(PetEntity pet,Container chest,ItemStack seed) {
        return Math.max(0,64-(chest==null?0:chest.countItem(seed.getItem()))-pet.inventory().countItem(seed.getItem()));
    }
    static boolean collect(PetEntity pet,ServerLevel level) {
        if(pet.cornerOne()==null || pet.cornerTwo()==null) return false;
        var chest=pet.chest();
        var seed=level.getEntitiesOfClass(ItemEntity.class,new AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(pet.cornerOne()), net.minecraft.world.phys.Vec3.atLowerCornerOf(pet.cornerTwo())).inflate(1,4,1),item->item.isAlive() && !item.hasPickUpDelay()
            && WoodReplanting.inArea(pet,item.blockPosition()) && WoodReplanting.plant(item.getItem())!=null && room(pet,chest,item.getItem())>0)
            .stream().filter(item->pet.inventory().canAddItem(item.getItem())).min(Comparator.comparingDouble(pet::distanceToSqr)).orElse(null);
        if(seed==null) return false;
        if(pet.distanceToSqr(seed)>4) {pet.status("Yerdeki fidanı stoklamak için almaya gidiyor");return WoodReplanting.approach(pet,level,seed.blockPosition());}
        int maximum=Math.min(room(pet,chest,seed.getItem()),seed.getItem().getCount());var portion=seed.getItem().copy();portion.setCount(maximum);
        var remainder=pet.inventory().addItem(portion);int taken=maximum-remainder.getCount();if(taken==0) return false;
        var left=seed.getItem().copy();left.shrink(taken);if(left.isEmpty()) seed.discard();else seed.setItem(left);
        pet.workTarget(null);pet.status("Fidan stoğu: tür başına en fazla 64");return true;
    }
}
