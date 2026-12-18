package com.mayk.sinek;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

public class FoodWandItem extends Item {
    public FoodWandItem(Properties properties) { super(properties); }

    public static InteractionResult bind(PetEntity pet, Player player, ItemStack wand) {
        if (!pet.ownedBy(player)) return InteractionResult.PASS;
        if (!pet.level().isClientSide() && player instanceof ServerPlayer serverPlayer) {
            PetItemData.edit(wand, tagData -> PetCompat.putUUID(tagData, "Pet", pet.getUUID()));
            WorkFeedback.success(serverPlayer, PetText.message("feedback.pet.yemek_cubugu_petine_baglandi", pet.getName()));
        }
        return InteractionResult.SUCCESS;
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (!(context.getLevel() instanceof ServerLevel level)
            || !(context.getPlayer() instanceof ServerPlayer player)) return InteractionResult.PASS;
        CompoundTag tag = PetItemData.nullable(context.getItemInHand());
        if (tag == null || !PetCompat.hasUUID(tag, "Pet")) {
            WorkFeedback.error(player, PetText.message("feedback.pet.once_yemek_cubugunu_bir_pete_bagla"));
            return InteractionResult.CONSUME;
        }
        Entity entity = level.getEntity(PetCompat.getUUID(tag, "Pet"));
        if (!(entity instanceof PetEntity pet) || !pet.ownedBy(player)) {
            WorkFeedback.error(player, PetText.message("feedback.pet.bagli_pet_bulunamadi"));
            return InteractionResult.CONSUME;
        }
        var pos = context.getClickedPos();
        if (!(level.getBlockState(pos).getBlock() instanceof WorkChestBlock block)
            || block.role() != ChestRole.FOOD) {
            WorkFeedback.error(player, PetText.message("feedback.pet.yemek_sepetine_sag_tikla"));
            return InteractionResult.CONSUME;
        }
        ChestRegistry registry = ChestRegistry.get(level.getServer());
        ChestRegistry.Entry existing = registry.at(level, pos);
        if(existing==null) registry.put(level, pos, player.getUUID(), ChestRole.FOOD);
        pet.setFoodBasket(pos);
        WorkFeedback.success(player, PetText.message("feedback.pet.yemek_sepeti_baglandi", pos.toShortString()));
        return InteractionResult.CONSUME;
    }
}
