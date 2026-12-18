package com.mayk.sinek;

import java.util.List;
import net.minecraft.nbt.CompoundTag;

/** Right-click and roster controls share unlocks and persisted desired values. */
final class CaretakerSettings {
    static final List<String> SPECIES=List.of("cow","sheep","pig","chicken");
    static String speciesName(String species) {return switch(species) {case "cow"->"İnek";case "sheep"->"Koyun";case "pig"->"Domuz";default->"Tavuk";};}
    record Option(String action,String field,String label,int tier) { }
    static final List<Option> OPTIONS=List.of(
        new Option("slaughter","Slaughter","Kesim",1),
        new Option("looting","UseLooting","Ganimet",2),
        new Option("cook_meat","CookMeat","Pişirme",3),
        new Option("eggs","CollectEggs","Yumurta toplama",2));

    static CompoundTag snapshot(PetEntity pet) {
        CompoundTag data=new CompoundTag();data.putString("Name",PetText.petName(pet));data.putInt("WorkLevel",pet.workLevel());
        data.putBoolean("Slaughter",pet.slaughter());data.putBoolean("UseLooting",pet.useLooting());
        data.putBoolean("CookMeat",pet.cookMeat());data.putBoolean("CollectEggs",pet.collectEggs());
        for(String species:SPECIES) {data.putInt("Limit_"+species,pet.animalLimit(species));data.putBoolean("Slaughter_"+species,pet.speciesSlaughter(species));}
        if(pet.cornerOne()!=null && pet.cornerTwo()!=null && pet.level() instanceof net.minecraft.server.level.ServerLevel level) {
            var animals=level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class,pet.workAreaBox(),animal->animal.isAlive() && pet.inArea(animal.blockPosition()));
            for(String species:SPECIES) data.putInt("Count_"+species,(int)animals.stream().filter(animal->switch(species) {
                case "cow"->animal instanceof net.minecraft.world.entity.animal.Cow;case "sheep"->animal instanceof net.minecraft.world.entity.animal.Sheep;
                case "pig"->animal instanceof net.minecraft.world.entity.animal.Pig;default->animal instanceof net.minecraft.world.entity.animal.Chicken;}).count());
        }
        return data;
    }
    static boolean change(CompoundTag data,String action) {
        return change(data,action,"");
    }
    static boolean change(CompoundTag data,String action,String key) {
        if(action.equals("species_slaughter") && SPECIES.contains(key) && data.getInt("WorkLevel")>=1) {
            String field="Slaughter_"+key;boolean value=!data.getBoolean(field);data.putBoolean(field,value);
            var pending=data.getCompound("Pending");pending.putBoolean(field,value);data.put("Pending",pending);return true;
        }
        if(action.equals("animal_limit") && PetJobRules.animalLimitCommand(key)) {
            String field="Limit_"+key.substring(1);int value=net.minecraft.util.Mth.clamp(data.getInt(field)+(key.charAt(0)=='+'?2:-2),0,64);
            data.putInt(field,value);var pending=data.getCompound("Pending");pending.putInt(field,value);data.put("Pending",pending);return true;
        }
        for(var option:OPTIONS) if(option.action().equals(action)) {
            if(data.getInt("WorkLevel")<option.tier()) return false;
            boolean value=!data.getBoolean(option.field());data.putBoolean(option.field(),value);
            CompoundTag pending=data.getCompound("Pending");pending.putBoolean(option.field(),value);data.put("Pending",pending);return true;
        }
        return false;
    }
    static void applyQueued(PetEntity pet,CompoundTag changes) {
        if(pet.kind()!=PetKind.CARETAKER) return;
        for(var option:OPTIONS) {
            if(!changes.contains(option.field()) || pet.workLevel()<option.tier()) continue;
            boolean value=changes.getBoolean(option.field());
            switch(option.action()) {
                case "slaughter" -> pet.slaughter(value);
                case "looting" -> pet.useLooting(value);
                case "cook_meat" -> pet.cookMeat(value);
                case "eggs" -> pet.collectEggs(value);
            }
        }
        for(String species:SPECIES) {
            if(changes.contains("Limit_"+species)) pet.animalLimit(species,changes.getInt("Limit_"+species));
            if(pet.workLevel()>=1 && changes.contains("Slaughter_"+species)) pet.speciesSlaughter(species,changes.getBoolean("Slaughter_"+species));
        }
    }
    static void toggle(PetEntity pet,String action) {
        toggle(pet,action,"");
    }
    static void toggle(PetEntity pet,String action,String key) {
        if(pet.kind()!=PetKind.CARETAKER) return;
        var data=snapshot(pet);if(change(data,action,key)) applyQueued(pet,data.getCompound("Pending"));
    }
}
