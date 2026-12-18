package com.mayk.sinek;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

public final class CourierWandItem extends Item {
    public CourierWandItem(Properties properties) { super(properties); }
    static InteractionResult bind(PetEntity pet, Player player, ItemStack wand) {
        if (!pet.ownedBy(player)) return InteractionResult.PASS;
        if (pet.kind() != PetKind.COURIER) {
            if (player instanceof ServerPlayer owner) WorkFeedback.error(owner, PetText.message("feedback.pet.bu_asayla_yalnizca_kargocu_secebilirsin"));
            return InteractionResult.sidedSuccess(pet.level().isClientSide);
        }
        if (player instanceof ServerPlayer owner) {
            PetItemData.edit(wand, tagData -> tagData.putUUID("Pet", pet.getUUID()));
            PetRosterData.get(owner.server).track(pet);
            WorkFeedback.success(owner, PetText.message("feedback.pet.kargocu_secildi_kaynak_sandiklarina_sag_tikla"));
        }
        return InteractionResult.sidedSuccess(pet.level().isClientSide);
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (!(context.getLevel() instanceof ServerLevel level) || !(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.PASS;
        var tag = PetItemData.nullable(context.getItemInHand());
        if (tag == null || !tag.hasUUID("Pet")) { WorkFeedback.error(player, PetText.message("feedback.pet.once_asayla_kendi_kargocuna_sag_tikla")); return InteractionResult.CONSUME; }
        var roster = PetRosterData.get(player.server);
        var result = roster.selectCourierChest(player, tag.getUUID("Pet"), context.getClickedPos());
        if (result.success()) WorkFeedback.success(player, result.message()); else WorkFeedback.error(player, result.message());
        return InteractionResult.CONSUME;
    }
}
