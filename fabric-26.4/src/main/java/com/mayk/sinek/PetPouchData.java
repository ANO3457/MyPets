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
        return PetCompat.savedData(server.overworld(), "sinek_pet_pouches", PetPouchData::new, PetPouchData::load, (data, registries) -> data.save(new CompoundTag(), registries));
    }
    static PetPouchData load(CompoundTag tag) {
        PetPouchData data=new PetPouchData();
        ListTag bags=tag.getListOrEmpty("Bags");
        java.util.Set<UUID> seen=new java.util.HashSet<>();
        for(int i=0;i<bags.size();i++) {
            CompoundTag row=bags.getCompoundOrEmpty(i);
            if(!PetCompat.hasUUID(row, "Id")) continue;
            List<CompoundTag> pets=new ArrayList<>();ListTag list=row.getListOrEmpty("Pets");
            for(int j=0;j<list.size() && pets.size()<PetTransportRules.CAPACITY;j++) {
                CompoundTag pet=list.getCompoundOrEmpty(j);
                if(PetCompat.hasUUID(pet.getCompoundOrEmpty("Entity"), "UUID") && seen.add(PetCompat.getUUID(pet.getCompoundOrEmpty("Entity"), "UUID"))) pets.add(pet.copy());
            }
            data.bags.put(PetCompat.getUUID(row, "Id"),pets);
        }
        return data;
    }
     public CompoundTag save(net.minecraft.core.HolderLookup.Provider registries)
    { return save(new CompoundTag(), registries); }
    CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        ListTag rows=new ListTag();
        bags.forEach((id,pets)-> {
            CompoundTag row=new CompoundTag();PetCompat.putUUID(row, "Id",id);
            ListTag list=new ListTag();pets.forEach(p->list.add(p.copy()));row.put("Pets",list);rows.add(row);
        });
        tag.put("Bags",rows);return tag;
    }
    List<CompoundTag> pets(UUID bag) { return bags.getOrDefault(bag,List.of()); }
    boolean stored(UUID pet) {
        return bags.values().stream().flatMap(List::stream).anyMatch(row->PetCompat.getUUID(row.getCompoundOrEmpty("Entity"), "UUID").equals(pet));
    }
    boolean add(UUID bag, CompoundTag entry) {
        var list=bags.computeIfAbsent(bag,k->new ArrayList<>());
        UUID id=PetCompat.getUUID(entry.getCompoundOrEmpty("Entity"), "UUID");
        if(list.size()>=PetTransportRules.CAPACITY || stored(id)) return false;
        list.add(entry.copy());setDirty();return true;
    }
    void remove(UUID bag, UUID pet) {
        var list=bags.get(bag);
        if(list!=null && list.removeIf(row->PetCompat.getUUID(row.getCompoundOrEmpty("Entity"), "UUID").equals(pet))) setDirty();
    }
}
