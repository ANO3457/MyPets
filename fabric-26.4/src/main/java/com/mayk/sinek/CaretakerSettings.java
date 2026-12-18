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
                case "cow"->animal instanceof net.minecraft.world.entity.animal.cow.Cow;case "sheep"->animal instanceof net.minecraft.world.entity.animal.sheep.Sheep;
                case "pig"->animal instanceof net.minecraft.world.entity.animal.pig.Pig;default->animal instanceof net.minecraft.world.entity.animal.chicken.Chicken;}).count());
        }
        return data;
    }
    static boolean change(CompoundTag data,String action) {
        return change(data,action,"");
    }
    static boolean change(CompoundTag data,String action,String key) {
        if(action.equals("species_slaughter") && SPECIES.contains(key) && data.getIntOr("WorkLevel", 0)>=1) {
            String field="Slaughter_"+key;boolean value=!data.getBooleanOr(field, false);data.putBoolean(field,value);
            var pending=data.getCompoundOrEmpty("Pending");pending.putBoolean(field,value);data.put("Pending",pending);return true;
        }
        if(action.equals("animal_limit") && PetJobRules.animalLimitCommand(key)) {
            String field="Limit_"+key.substring(1);int value=PetCompat.clamp(data.getIntOr(field, 0)+(key.charAt(0)=='+'?2:-2),0,64);
            data.putInt(field,value);var pending=data.getCompoundOrEmpty("Pending");pending.putInt(field,value);data.put("Pending",pending);return true;
        }
        for(var option:OPTIONS) if(option.action().equals(action)) {
            if(data.getIntOr("WorkLevel", 0)<option.tier()) return false;
            boolean value=!data.getBooleanOr(option.field(), false);data.putBoolean(option.field(),value);
            CompoundTag pending=data.getCompoundOrEmpty("Pending");pending.putBoolean(option.field(),value);data.put("Pending",pending);return true;
        }
        return false;
    }
    static void applyQueued(PetEntity pet,CompoundTag changes) {
        if(pet.kind()!=PetKind.CARETAKER) return;
        for(var option:OPTIONS) {
            if(!changes.contains(option.field()) || pet.workLevel()<option.tier()) continue;
            boolean value=changes.getBooleanOr(option.field(), false);
            switch(option.action()) {
                case "slaughter" -> pet.slaughter(value);
                case "looting" -> pet.useLooting(value);
                case "cook_meat" -> pet.cookMeat(value);
                case "eggs" -> pet.collectEggs(value);
            }
        }
        for(String species:SPECIES) {
            if(changes.contains("Limit_"+species)) pet.animalLimit(species,changes.getIntOr("Limit_"+species, 0));
            if(pet.workLevel()>=1 && changes.contains("Slaughter_"+species)) pet.speciesSlaughter(species,changes.getBooleanOr("Slaughter_"+species, false));
        }
    }
    static void toggle(PetEntity pet,String action) {
        toggle(pet,action,"");
    }
    static void toggle(PetEntity pet,String action,String key) {
        if(pet.kind()!=PetKind.CARETAKER) return;
        var data=snapshot(pet);if(change(data,action,key)) applyQueued(pet,data.getCompoundOrEmpty("Pending"));
    }
}
