package com.mayk.sinek;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

final class WoodSettings {
    static void upgrade(CompoundTag data) {
        if(data.contains("Saplings")) return;
        var seeds=new ListTag();var seen=new java.util.HashSet<String>();var logs=data.getList("Found",10);
        for(int i=0;i<logs.size();i++) {
            var old=logs.getCompound(i);String seed=WoodSaplings.resolve(old.getString("Key"));
            if(seed==null || !seen.add(seed)) continue;
            var row=new CompoundTag();row.putString("Key",seed);row.putBoolean("SaplingDisabled",old.getBoolean("SaplingDisabled"));seeds.add(row);
        }
        data.put("Saplings",seeds);
    }
    static CompoundTag snapshot(PetEntity pet) {
        WoodSaplings.scan(pet);
        CompoundTag data=new CompoundTag();data.putString("Name",PetText.petName(pet));data.putInt("WorkLevel",pet.workLevel());
        data.putBoolean("PlantSaplings",pet.plantSaplings());data.putBoolean("CollectLeaves",pet.collectLeaves());data.putString("Priority",pet.priority());
        ListTag rows=new ListTag();
        for(String key:new java.util.TreeSet<>(pet.discoveries().keySet())) {
            CompoundTag row=new CompoundTag();row.putString("Key",key);row.putBoolean("Disabled",pet.disabled().contains(key));
            rows.add(row);
        }
        data.put("Found",rows);
        ListTag seeds=new ListTag();
        for(String key:new java.util.TreeSet<>(pet.knownSaplings())) {
            if(!key.equals(WoodSaplings.resolve(key))) continue;
            CompoundTag row=new CompoundTag();row.putString("Key",key);row.putBoolean("SaplingDisabled",pet.disabledSaplings().contains(key));seeds.add(row);
        }
        data.put("Saplings",seeds);return data;
    }
    static void applyQueued(PetEntity pet,CompoundTag changes) {
        if(changes.contains("PlantSaplings")) pet.plantSaplings(changes.getBoolean("PlantSaplings"));
        if(changes.contains("CollectLeaves")) pet.collectLeaves(changes.getBoolean("CollectLeaves"));
        for(String key:changes.getCompound("Cut").getAllKeys()) {
            if(changes.getCompound("Cut").getBoolean(key)) pet.disabled().add(key);else pet.disabled().remove(key);
        }
        for(String key:changes.getCompound("Plant").getAllKeys()) {
            String seed=WoodSaplings.resolve(key);if(seed==null) continue;
            WoodSaplings.migrate(pet);pet.knownSaplings().add(seed);
            if(changes.getCompound("Plant").getBoolean(key)) pet.disabledSaplings().add(seed);else pet.disabledSaplings().remove(seed);
        }
        if(changes.contains("Priority")) pet.setPriority(changes.getString("Priority"));
        if(pet.disabled().contains(pet.priority())) pet.setPriority("");
    }
    static boolean change(CompoundTag data,String action,String key) {
        boolean legacy=!data.contains("Saplings");upgrade(data);
        CompoundTag changes=data.getCompound("Pending");
        if(action.equals("saplings") || action.equals("leaves")) {
            if(data.getInt("WorkLevel")<(action.equals("saplings")?1:3)) return false;
            String field=action.equals("saplings")?"PlantSaplings":"CollectLeaves";
            data.putBoolean(field,!data.getBoolean(field));changes.putBoolean(field,data.getBoolean(field));
        } else {
            boolean planting=action.equals("sapling_type");String selected=planting && legacy?WoodSaplings.resolve(key):key;
            ListTag rows=data.getList(planting?"Saplings":"Found",10);CompoundTag row=null;
            for(int i=0;i<rows.size();i++) if(rows.getCompound(i).getString("Key").equals(selected)) row=rows.getCompound(i);
            if(row==null) return false;
            if(action.equals("sapling_type")) {
                String seed=WoodSaplings.resolve(selected);
                if(data.getInt("WorkLevel")<1 || seed==null) return false;
                row.putBoolean("SaplingDisabled",!row.getBoolean("SaplingDisabled"));
                CompoundTag planted=changes.getCompound("Plant");planted.putBoolean(seed,row.getBoolean("SaplingDisabled"));changes.put("Plant",planted);
            } else if(action.equals("toggle")) {
                row.putBoolean("Disabled",!row.getBoolean("Disabled"));CompoundTag cut=changes.getCompound("Cut");cut.putBoolean(key,row.getBoolean("Disabled"));changes.put("Cut",cut);
                if(row.getBoolean("Disabled") && data.getString("Priority").equals(key)) {data.putString("Priority","");changes.putString("Priority","");}
            } else if(action.equals("priority")) {
                String priority=key.equals(data.getString("Priority"))?"":key;data.putString("Priority",priority);changes.putString("Priority",priority);
                if(!priority.isEmpty()) {row.putBoolean("Disabled",false);CompoundTag cut=changes.getCompound("Cut");cut.putBoolean(key,false);changes.put("Cut",cut);}
            } else return false;
        }
        data.put("Pending",changes);return true;
    }
}
