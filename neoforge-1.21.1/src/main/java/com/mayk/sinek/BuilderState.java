package com.mayk.sinek;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Job progress is saved with the pet, independently of mastery and carried materials. */
final class BuilderState {
    ItemStack sample=ItemStack.EMPTY;
    boolean selecting,started,done;
    int cursor,placed,pending,remaining;
    float yaw;
    long nextPlace,retryAt,targetSince;
    String notice="";
    void resetArea() {started=false;done=false;selecting=true;cursor=placed=pending=remaining=0;nextPlace=retryAt=targetSince=0;notice="";}
    int interval(PetEntity pet) {return new int[]{6,4,2,1}[pet.workLevel()];}
    int capacity(PetEntity pet) {return new int[]{1,2,4,6}[pet.workLevel()]*Math.max(1,sample.getMaxStackSize());}
    void save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putInt("ScanVersion",2);
        tag.put("Sample",sample.saveOptional(registries));tag.putBoolean("Selecting",selecting);tag.putBoolean("Started",started);tag.putBoolean("Done",done);
        tag.putInt("Cursor",cursor);tag.putInt("Placed",placed);tag.putInt("Pending",pending);tag.putInt("Remaining",remaining);tag.putFloat("Yaw",yaw);
    }
    void load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        sample=ItemStack.parseOptional(registries, tag.getCompound("Sample"));selecting=tag.getBoolean("Selecting");started=tag.getBoolean("Started");done=tag.getBoolean("Done");
        cursor=Math.max(0,Math.min(32768,tag.getInt("Cursor")));placed=Math.max(0,tag.getInt("Placed"));pending=Math.max(0,tag.getInt("Pending"));remaining=Math.max(0,tag.getInt("Remaining"));yaw=tag.getFloat("Yaw");
        // Earlier versions scanned rows in a different order. Revisit their holes without
        // removing built blocks, charging twice, or discarding carried materials.
        if(tag.getInt("ScanVersion")<2 && started) {cursor=0;pending=0;done=false;}
        nextPlace=retryAt=targetSince=0;notice="";
    }
    void screen(PetEntity pet,CompoundTag tag) {
        tag.putString("BuilderBlock",sample.isEmpty()?"Seçilmedi":sample.getHoverName().getString());
        tag.putBoolean("BuilderSelecting",selecting);tag.putBoolean("BuilderStarted",started);tag.putBoolean("BuilderDone",done);
        tag.putInt("BuilderPlaced",placed);tag.putInt("BuilderPending",pending);tag.putInt("BuilderRemaining",remaining);tag.putInt("BuilderCapacity",capacity(pet));tag.putInt("BuilderInterval",interval(pet));
    }
}
