package com.mayk.sinek;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

final class CopyWandItem extends Item {
    CopyWandItem(Properties settings) {super(settings);}
    static InteractionResult interact(Player player,Level level,InteractionHand hand,BlockHitResult hit) {
        var stack=player.getItemInHand(hand);if(!stack.is(Sinek.COPY_WAND) || player.isSpectator())return InteractionResult.PASS;
        return level.isClientSide?InteractionResult.SUCCESS:stack.useOn(new UseOnContext(player,hand,hit));
    }
    static InteractionResult bind(PetEntity pet,Player player,ItemStack wand) {
        if(player instanceof ServerPlayer owner) {
            if(pet.kind()!=PetKind.COPIER || !pet.ownedBy(owner))WorkFeedback.error(owner,PetText.message("feedback.pet.bu_asa_yalniz_kendi_kopyaci_petine_baglanir"));
            else {
                CopySelection.cancel(owner);
                PetItemData.edit(wand, tagData -> tagData.putUUID("CopyPet",pet.getUUID()));PetItemData.edit(wand, tagData -> tagData.remove("First"));
                PetPackets.open(owner,pet);
            }
        }
        return InteractionResult.sidedSuccess(pet.level().isClientSide);
    }
    static void open(ServerPlayer owner,ItemStack wand) {
        var tag=PetItemData.read(wand);
        var pet=tag.hasUUID("CopyPet")?PetRosterData.findLoaded(owner.server,tag.getUUID("CopyPet")):null;
        if(pet!=null && pet.kind()==PetKind.COPIER && pet.ownedBy(owner) && pet.level()==owner.level())PetPackets.open(owner,pet);
        else WorkFeedback.error(owner,PetText.message("feedback.pet.asayi_once_kendi_kopyaci_petine_dokundur_bagli"));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        if(player instanceof ServerPlayer owner) open(owner,player.getItemInHand(hand));
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        if(context.getPlayer() instanceof ServerPlayer owner && !owner.isSpectator() && owner.mayBuild()) {
            if(!CopySelection.click(owner,context.getItemInHand(),context.getClickedPos(),context.getClickedFace()))open(owner,context.getItemInHand());
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }
}
