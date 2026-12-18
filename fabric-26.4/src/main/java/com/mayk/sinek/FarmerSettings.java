package com.mayk.sinek;

import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BonemealableBlock;

/** Bounded survey of loaded field columns, including crops supplied by other mods. */
final class FarmerSettings {
    private static final WeakHashMap<PetEntity, Survey> SURVEYS=new WeakHashMap<>();
    private static final class Survey {
        int cursor;
        final Map<Long,String> crops=new HashMap<>();
    }
    static void clear(PetEntity pet) {SURVEYS.remove(pet);}
    static void scan(PetEntity pet,ServerLevel level) {
        if(pet.kind()!=PetKind.FARMER || pet.areaVolume()==0) return;
        Survey survey=SURVEYS.computeIfAbsent(pet,p->new Survey());
        for(int i=0;i<Math.min(256,pet.areaVolume());i++) {
            BlockPos sample=pet.areaAt(survey.cursor++);
            if(sample==null) continue;
            for(int dy=-1;dy<=4;dy++) {
                BlockPos pos=sample.above(dy);
                if(!PetWork.inFarmArea(pet,pos) || !level.hasChunkAt(pos)) continue;
                String crop=PetWork.cropId(level.getBlockState(pos));
                if(crop==null) {survey.crops.remove(pos.asLong());continue;}
                pet.discoveries().putIfAbsent(crop,0);
                if(survey.crops.containsKey(pos.asLong()) || survey.crops.size()<4096) survey.crops.put(pos.asLong(),crop);
            }
        }
    }
    static BlockPos priorityTarget(PetEntity pet,ServerLevel level,boolean boneMeal,java.util.function.Predicate<BlockPos> available) {
        if(pet.priority().isEmpty()) return null;
        Survey survey=SURVEYS.get(pet);if(survey==null) return null;
        BlockPos best=null;double score=Double.NEGATIVE_INFINITY;
        var it=survey.crops.entrySet().iterator();
        while(it.hasNext()) {
            var entry=it.next();BlockPos pos=BlockPos.of(entry.getKey());
            if(!PetWork.inFarmArea(pet,pos)) {it.remove();continue;}
            if(!level.hasChunkAt(pos) || !entry.getValue().equals(pet.priority()) || !available.test(pos)) continue;
            var state=level.getBlockState(pos);String crop=PetWork.cropId(state);
            if(!entry.getValue().equals(crop)) {it.remove();continue;}
            if(!PetWork.acceptsCrop(pet,crop) || FarmerSafety.avoids(pet,state)) continue;
            boolean mature=CropCompatibility.mature(level,pos,state);
            if(!mature && !(boneMeal && state.getBlock() instanceof BonemealableBlock growing
                && growing.isValidBonemealTarget(level,pos,state,net.minecraft.world.level.block.BonemealSource.INTERACTION))) continue;
            double value=(mature?10000:0)-pet.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5);
            if(value>score) {score=value;best=pos;}
        }
        return best;
    }
    static CompoundTag snapshot(PetEntity pet) {
        var data=new CompoundTag();data.putString("Name",PetText.petName(pet));data.putString("Priority",pet.priority());data.putString("Crop",pet.crop());
        var rows=new ListTag();pet.discoveries().keySet().stream().sorted().forEach(key->{var row=new CompoundTag();row.putString("Key",key);rows.add(row);});data.put("Found",rows);return data;
    }
    static boolean change(CompoundTag data,String key) {
        var rows=data.getListOrEmpty("Found");
        for(int i=0;i<rows.size();i++) if(rows.getCompoundOrEmpty(i).getStringOr("Key", "").equals(key)) {
            String selected=key.equals(data.getStringOr("Priority", ""))?"":key;
            data.putString("Priority",selected);data.putString("PendingPriority",selected);data.putString("Crop","auto");return true;
        }
        return false;
    }
    static void applyQueued(PetEntity pet,CompoundTag data) {
        if(!data.contains("PendingPriority")) return;
        String priority=data.getStringOr("PendingPriority", "");
        if(!priority.isEmpty() && !pet.discoveries().containsKey(priority)) return;
        pet.setPriority(priority);pet.setCrop("auto");PetWork.clearFarmerState(pet);PetWork.cancelBreak(pet);pet.getNavigation().stop();
    }
}
