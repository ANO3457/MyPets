package com.mayk.sinek;

import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** Pick up all reachable eggs along work trips, plus occasional bounded cleanup trips. */
final class CaretakerEggs {
    private static final WeakHashMap<PetEntity,Long> NEXT=new WeakHashMap<>(),TRIPS=new WeakHashMap<>();
    private CaretakerEggs() { }
    static void clear(PetEntity pet) {NEXT.remove(pet);TRIPS.remove(pet);}
    static boolean enabled(PetEntity pet) {return pet.workLevel()>=2 && pet.collectEggs() && pet.cornerOne()!=null && pet.cornerTwo()!=null;}
    static boolean active(PetEntity pet) {return enabled(pet) && TRIPS.containsKey(pet);}
    private static boolean egg(PetEntity pet,ItemEntity item) {
        return item.isAlive() && !item.hasPickUpDelay() && item.getItem().is(Items.EGG) && pet.inArea(item.blockPosition());
    }
    static int nearby(PetEntity pet,ServerLevel level) {
        if(!enabled(pet)) {TRIPS.remove(pet);return 0;}
        int count=0;
        for(var item:level.getEntitiesOfClass(ItemEntity.class,pet.getBoundingBox().inflate(3),entity->egg(pet,entity))) {
            if(pet.distanceToSqr(item)>9) continue;
            var hit=level.clip(new net.minecraft.world.level.ClipContext(pet.getEyePosition(),item.position().add(0,.1,0),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,net.minecraft.world.level.ClipContext.Fluid.NONE,pet));
            if(hit.getType()!=net.minecraft.world.phys.HitResult.Type.MISS) continue;
            int original=item.getItem().getCount();var remainder=pet.inventory().addItem(item.getItem().copy());
            count+=original-remainder.getCount();
            if(remainder.isEmpty()) item.discard();else item.setItem(remainder);
        }
        return count;
    }
    static boolean tour(PetEntity pet,ServerLevel level) {
        if(!enabled(pet)) {TRIPS.remove(pet);return false;}
        long now=level.getGameTime();boolean active=TRIPS.containsKey(pet);
        if(!active && now<NEXT.getOrDefault(pet,0L)) return false;
        if(active && (now>=TRIPS.get(pet) || pet.inventory().countItem(Items.EGG)>=256)) {finish(pet,now);return false;}
        var target=level.getEntitiesOfClass(ItemEntity.class,pet.workAreaBox(),entity->egg(pet,entity))
            .stream().filter(item->pet.inventory().canAddItem(item.getItem())).min(java.util.Comparator.comparingDouble(pet::distanceToSqr)).orElse(null);
        if(target==null) {finish(pet,now);return false;}
        if(!active) TRIPS.put(pet,now+600);
        pet.status("Ustalık: alandaki yumurtaları topluyor");
        PetFlightPath.to(pet,level,target.blockPosition(),2.25);
        return true;
    }
    private static void finish(PetEntity pet,long now) {TRIPS.remove(pet);NEXT.put(pet,now+200);}
}
