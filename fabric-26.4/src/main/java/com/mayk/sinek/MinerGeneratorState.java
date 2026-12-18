package com.mayk.sinek;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Permanent five-apple unlock; mode and real inventory belong to the existing miner. */
final class MinerGeneratorState {
    int apples,cursor;
    long collected,lastDelivery;
    boolean unlocked() {return apples>=5;}
    void feed(PetEntity pet,ServerPlayer owner,ItemStack held) {
        if(!pet.ownedBy(owner) || pet.kind()!=PetKind.MINER || unlocked())return;
        if(!owner.getAbilities().instabuild)held.shrink(1);
        apples++;pet.satiety(pet.satiety()+40);pet.heal(3);
        WorkFeedback.success(owner,(unlocked() ? PetText.message("feedback.pet.tas_jeneratoru_modu_acildi_p_veya_sag") : PetText.message("feedback.pet.tas_jeneratoru_kilidi_5_altin_elma", apples)));
    }
    boolean toggle(PetEntity pet) {
        if(pet.kind()!=PetKind.MINER || !unlocked())return false;
        pet.stoneGenerator(!pet.stoneGenerator());
        pet.resetAssignment(false);cursor=0;lastDelivery=0;
        ChestMastery.sync(pet);
        pet.status(pet.stoneGenerator()?"Taş modu: alan asasıyla su–lav düzeneğinin iki köşesini seç":"Normal madenci: alanını tekrar seç");
        return true;
    }
    void save(PetEntity pet,CompoundTag tag) {tag.putInt("Apples",apples);tag.putBoolean("Enabled",pet.stoneGenerator());tag.putLong("Collected",collected);}
    void load(PetEntity pet,CompoundTag tag) {apples=Math.max(0,Math.min(5,tag.getIntOr("Apples", 0)));collected=Math.max(0,tag.getLongOr("Collected", 0L));pet.stoneGenerator(unlocked() && tag.getBooleanOr("Enabled", false));cursor=0;lastDelivery=0;}
    void screen(PetEntity pet,CompoundTag tag) {tag.putInt("GeneratorApples",apples);tag.putBoolean("GeneratorUnlocked",unlocked());tag.putBoolean("StoneGenerator",pet.stoneGenerator());tag.putInt("GeneratorOutputs",StoneGeneratorWork.outputCount(pet));tag.putLong("GeneratorCollected",collected);}
}
