package com.mayk.sinek;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Contents live in world data. Copying an item cannot clone the pets it references. */
final class PetPouchData extends SavedData {
    private final Map<UUID,List<CompoundTag>> bags=new HashMap<>();
    static PetPouchData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(PetPouchData::new, (tag, registries) -> load(tag), null),"sinek_pet_pouches");
    }
    static PetPouchData load(CompoundTag tag) {
        PetPouchData data=new PetPouchData();
        ListTag bags=tag.getList("Bags",10);
        java.util.Set<UUID> seen=new java.util.HashSet<>();
        for(int i=0;i<bags.size();i++) {
            CompoundTag row=bags.getCompound(i);
            if(!row.hasUUID("Id")) continue;
            List<CompoundTag> pets=new ArrayList<>();ListTag list=row.getList("Pets",10);
            for(int j=0;j<list.size() && pets.size()<PetTransportRules.CAPACITY;j++) {
                CompoundTag pet=list.getCompound(j);
                if(pet.getCompound("Entity").hasUUID("UUID") && seen.add(pet.getCompound("Entity").getUUID("UUID"))) pets.add(pet.copy());
            }
            data.bags.put(row.getUUID("Id"),pets);
        }
        return data;
    }
    @Override public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag rows=new ListTag();
        bags.forEach((id,pets)-> {
            CompoundTag row=new CompoundTag();row.putUUID("Id",id);
            ListTag list=new ListTag();pets.forEach(p->list.add(p.copy()));row.put("Pets",list);rows.add(row);
        });
        tag.put("Bags",rows);return tag;
    }
    List<CompoundTag> pets(UUID bag) { return bags.getOrDefault(bag,List.of()); }
    boolean stored(UUID pet) {
        return bags.values().stream().flatMap(List::stream).anyMatch(row->row.getCompound("Entity").getUUID("UUID").equals(pet));
    }
    boolean add(UUID bag, CompoundTag entry) {
        var list=bags.computeIfAbsent(bag,k->new ArrayList<>());
        UUID id=entry.getCompound("Entity").getUUID("UUID");
        if(list.size()>=PetTransportRules.CAPACITY || stored(id)) return false;
        list.add(entry.copy());setDirty();return true;
    }
    void remove(UUID bag, UUID pet) {
        var list=bags.get(bag);
        if(list!=null && list.removeIf(row->row.getCompound("Entity").getUUID("UUID").equals(pet))) setDirty();
    }
}
