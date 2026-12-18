package com.mayk.sinek;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Loaded-time hunger only. Critical hunger pauses work without deleting its progress. */
final class PetHunger {
    static int nutrition(ItemStack food) {
        if (!FoodSupply.food(food)) return 0;
        if (food.is(Items.GOLDEN_APPLE) || food.is(Items.ENCHANTED_GOLDEN_APPLE)) return 40;
        if (food.is(Items.GOLDEN_CARROT)) return 30;
        if (food.is(Items.APPLE)) return 16;
        if (food.is(Items.CARROT) || food.is(Items.POTATO) || food.is(Items.BEETROOT)) return 12;
        var properties=food.get(net.minecraft.core.component.DataComponents.FOOD);
        return properties==null ? 12 : Math.max(8,Math.min(35,properties.nutrition()*4));
    }
    static int drainInterval(boolean working, boolean travelling) { return working ? (travelling ? 400 : 240) : 1200; }
    static boolean eat(PetEntity pet) {
        if(pet.satiety()>=100) {pet.eatingToFull(false);return false;}
        if(pet.satiety()<=20) pet.eatingToFull(true);
        if(!pet.eatingToFull() || pet.level().getGameTime()<pet.nextMealTick()) return false;
        for(int i=0;i<3;i++) {
            ItemStack stack=pet.foodInventory().getItem(i);
            int nutrition=nutrition(stack);
            if(nutrition<=0) continue;
            pet.satiety(pet.satiety()+nutrition);
            pet.nextMealTick(pet.level().getGameTime()+20);
            if(pet.satiety()>=100) pet.eatingToFull(false);
            stack.shrink(1); pet.foodInventory().setChanged();
            pet.heal(1.0F);
            if (pet.level() instanceof ServerLevel level) {
                level.playSound(null,pet.blockPosition(),net.minecraft.sounds.SoundEvents.GENERIC_EAT,
                    net.minecraft.sounds.SoundSource.NEUTRAL,.25F,1.2F);
            }
            return true;
        }
        return false;
    }
    static void tick(PetEntity pet, ServerLevel level) {
        if(!pet.isTame()) return;
        if(pet.tickCount%80==0 && pet.satiety()>=90 && pet.getHealth()<pet.getMaxHealth()
            && level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.NATURAL_HEALTH_REGENERATION)) {
            pet.heal(1.0F); pet.satiety(pet.satiety()-1);
        }
        boolean working=pet.workEnabled() && pet.hasWorkLocation()
            && !pet.status().contains("bekliyor") && !pet.status().contains("Aç:");
        boolean travel=pet.kind()==PetKind.MINER && pet.miningTripMode()!=0 || pet.status().contains("taşıyor") || pet.status().contains("gidiyor");
        pet.hungerTicks(pet.hungerTicks()+1);
        if(pet.hungerTicks()>=drainInterval(working,travel)) {
            pet.hungerTicks(0); pet.satiety(pet.satiety()-1);
        }
        if(pet.tickCount%20==0) {
            eat(pet);
            FoodSupply.tick(pet,level);
            eat(pet);
            int phase=pet.satiety()==0 ? 2 : pet.satiety()<=20 ? 1 : 0;
            if(phase!=pet.hungerNotice()) {
                if(pet.getOwner() instanceof ServerPlayer owner) {
                    if(phase==2) WorkFeedback.error(owner,PetText.message("feedback.pet.ac_kaldi_yiyecek_bekliyor", pet.getName()));
                    else if(phase==1) WorkFeedback.pending(owner,PetText.message("feedback.pet.yemegi_azaldi", pet.getName()));
                    else if(pet.hungerNotice()>0) WorkFeedback.success(owner,PetText.message("feedback.pet.karni_doydu", pet.getName()));
                }
                pet.hungerNotice(phase);
            }
        }
    }
    /** Miner gets home along its recorded safe route before detouring to a food basket. */
    static boolean handleNeed(PetEntity pet, ServerLevel level) {
        if(pet.satiety()<=20) pet.eatingToFull(true);
        if(pet.satiety()>=100 || pet.satiety()>20 && !pet.eatingToFull()) {
            if(pet.foodDetour()) PetFlightPath.clear(pet);
            pet.foodDetour(false);return false;
        }
        if(!pet.workEnabled()) {
            if(pet.satiety()==0) {pet.status("Aç: yiyecek bekliyor");pet.getNavigation().stop();}
            return pet.satiety()==0;
        }
        if(pet.satiety()<=20 && pet.kind()==PetKind.MINER && !pet.stoneGenerator() && pet.chestPos()!=null && !pet.foodDetour()
            && pet.distanceToSqr(pet.chestPos().getX()+.5,pet.chestPos().getY()+1,pet.chestPos().getZ()+.5)>PetFlightPath.depositRangeSquared(pet)) {
            MinerWork.returnForFood(pet,level);
            return true;
        }
        if(pet.satiety()<=20 && pet.kind()==PetKind.MINER && !pet.stoneGenerator() && pet.miningTripMode()==1 && !pet.foodDetour()) {
            var output=pet.chest();
            // Home was reached, but a full chest must not prevent hunger recovery.
            if(output!=null && PetWork.hasCargo(pet) && !PetWork.canDeposit(pet,output)) {
                PetWork.closeChest(pet);pet.foodDetour(true);
            } else {MinerWork.returnForFood(pet,level);return true;}
        }
        if(pet.kind()==PetKind.MINER && pet.chestPos()!=null) pet.foodDetour(true);
        // A food stop during the outward leg must not overwrite the saved mine endpoint.
        BlockPos basket=pet.foodBasketPos();
        if(basket!=null && level.hasChunkAt(basket) && pet.foodBasketAvailable(level)) {
            FoodSupply.tick(pet,level);
            eat(pet);
            if(pet.satiety()>=100) {PetFlightPath.clear(pet);pet.foodDetour(false);return false;}
            var inventory=WorkChestAccess.at(level,basket);
            boolean available=false;
            if(inventory!=null) for(int i=0;i<inventory.getContainerSize();i++) if(FoodSupply.food(inventory.getItem(i))) {available=true;break;}
            if(available) {
                if(!pet.foodDetour()) {PetWork.cancelAnimations(pet);pet.foodDetour(true);}
                PetFlightPath.approach(pet,level,basket);
                pet.status("Yemek sepetine gidiyor"); return true;
            }
        }
        if(pet.satiety()>20) {pet.foodDetour(false);return false;}
        if(pet.satiety()>0 && !(pet.kind()==PetKind.MINER && pet.foodDetour())) return false;
        // Enter waiting once: cancelling every tick would repeatedly throw away an unfinished route.
        if(!pet.foodDetour()) {PetWork.cancelAnimations(pet);pet.foodDetour(true);}
        BlockPos home=pet.chestPos();
        if(home!=null && level.hasChunkAt(home)) {
            if(!PetFlightPath.readyToDeposit(pet,level,home))
                PetFlightPath.approachDeposit(pet,level,home);
            else {PetFlightPath.clear(pet);pet.getNavigation().stop();pet.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);}
        } else {
            PetFlightPath.clear(pet);pet.getNavigation().stop();pet.getMoveControl().setWantedPosition(pet.getX(),pet.getY(),pet.getZ(),0);
            pet.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        }
        pet.status(pet.satiety()==0 ? "Aç: yiyecek bekliyor" : "Yemek bekliyor; kazı noktası korunuyor"); return true;
    }
}
