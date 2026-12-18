package com.mayk.sinek;

import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/** Planting identity belongs to the seed item, never to the wood it produces. */
final class WoodSaplings {
    private static final WeakHashMap<PetEntity,Integer> CURSORS=new WeakHashMap<>();
    private WoodSaplings() { }
    static String key(Item item) {
        return WoodReplanting.plant(new ItemStack(item))==null?null:BuiltInRegistries.ITEM.getKey(item).toString();
    }
    // Old saves and queued P actions used log IDs. Translate only their matching seed.
    static String resolve(String saved) {
        var id=Identifier.tryParse(saved);
        if(id==null) return null;
        Item seed=BuiltInRegistries.ITEM.getValue(id);String key=key(seed);
        if(key!=null) return key;
        seed=WoodCompatibility.sapling(saved);return seed==null?null:key(seed);
    }
    static void remember(PetEntity pet,ItemStack stack) {
        if(stack.isEmpty()) return;
        String key=key(stack.getItem());
        if(key!=null && pet.knownSaplings().size()<4096) pet.knownSaplings().add(key);
    }
    static void migrate(PetEntity pet) {
        var old=java.util.List.copyOf(pet.disabledSaplings());
        for(String saved:old) {
            String key=resolve(saved);
            if(key==null) continue; // Keep unavailable mod IDs for when that mod returns.
            pet.disabledSaplings().remove(saved);pet.disabledSaplings().add(key);pet.knownSaplings().add(key);
        }
    }
    private static void inventory(PetEntity pet,Container inventory) {
        if(inventory!=null) for(int i=0;i<inventory.getContainerSize();i++) remember(pet,inventory.getItem(i));
    }
    static void scan(PetEntity pet) {
        if(pet.kind()!=PetKind.WOODCUTTER || !(pet.level() instanceof ServerLevel level)) return;
        migrate(pet);inventory(pet,pet.inventory());inventory(pet,pet.chest());
        // Preserve availability of the old vanilla planting controls after an upgrade.
        for(String wood:pet.discoveries().keySet()) {
            Item seed=WoodCompatibility.sapling(wood);if(seed!=null) remember(pet,new ItemStack(seed));
        }
        if(pet.areaVolume()==0) return;
        for(var drop:level.getEntitiesOfClass(ItemEntity.class,new AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(pet.cornerOne()), net.minecraft.world.phys.Vec3.atLowerCornerOf(pet.cornerTwo())).inflate(1,4,1),
            item->item.isAlive() && WoodReplanting.inArea(pet,item.blockPosition()))) remember(pet,drop.getItem());
        int cursor=CURSORS.getOrDefault(pet,0);
        for(int i=0;i<Math.min(256,pet.areaVolume());i++) {
            BlockPos sample=pet.areaAt(cursor++);
            for(int dy=-1;dy<=1;dy++) {
                BlockPos pos=sample.above(dy);
                if(!WoodReplanting.inArea(pet,pos) || level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null) continue;
                remember(pet,new ItemStack(level.getBlockState(pos).getBlock().asItem()));
            }
        }
        CURSORS.put(pet,cursor);
    }
}
