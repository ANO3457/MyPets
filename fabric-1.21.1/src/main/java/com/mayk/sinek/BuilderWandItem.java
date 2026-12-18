package com.mayk.sinek;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

final class BuilderWandItem extends PetWandItem {
    BuilderWandItem(Properties properties) {super(properties);}
    static InteractionResult interact(Player player,net.minecraft.world.level.Level level,net.minecraft.world.InteractionHand hand,net.minecraft.world.phys.BlockHitResult hit) {
        var stack=player.getItemInHand(hand);
        if(player.isSpectator() || !stack.is(Sinek.BUILDER_WAND)) return InteractionResult.PASS;
        if(!PetItemData.has(stack) || !PetItemData.nullable(stack).hasUUID("Pet")) {
            if(player instanceof ServerPlayer owner) WorkFeedback.error(owner,PetText.message("feedback.pet.i_nsaatci_asasiyla_once_kendi_insaatci_petine"));
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return level.isClientSide?InteractionResult.SUCCESS:stack.useOn(new net.minecraft.world.item.context.UseOnContext(player,hand,hit));
    }
    public static InteractionResult bind(PetEntity pet,Player player,ItemStack stack) {
        if(!pet.ownedBy(player)) return InteractionResult.PASS;
        if(pet.kind()!=PetKind.BUILDER) {if(player instanceof ServerPlayer owner) WorkFeedback.error(owner,PetText.message("feedback.pet.bu_asa_yalniz_insaatci_petine_baglanir"));return InteractionResult.sidedSuccess(pet.level().isClientSide);}
        if(player instanceof ServerPlayer owner) {
            var tag=PetItemData.read(stack);tag.putUUID("Pet",pet.getUUID());tag.remove("FirstCorner");PetItemData.write(stack,tag);
            WorkFeedback.success(owner,PetText.message("feedback.pet.secildi_iki_koseye_tikla_egilerek_de_alan", pet.getName()));
        }
        return InteractionResult.sidedSuccess(pet.level().isClientSide);
    }
}
