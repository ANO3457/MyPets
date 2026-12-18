package com.mayk.sinek;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class ConcentratedExperienceBottleItem extends Item {
    public static final int BOTTLE_COUNT = 9;

    public ConcentratedExperienceBottleItem(Properties properties) {
        super(properties);
    }

    static int rollExperience(RandomSource random) {
        int experience = 0;
        for (int i = 0; i < BOTTLE_COUNT; i++) {
            experience += 3 + random.nextInt(5) + random.nextInt(5);
        }
        return experience;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.isEmpty() || player.getCooldowns().isOnCooldown(stack)) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            player.giveExperiencePoints(rollExperience(player.getRandom()));
            player.awardStat(Stats.ITEM_USED.get(this));
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
            player.getCooldowns().addCooldown(stack, 10);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
        }
        return InteractionResult.SUCCESS;
    }

    private void legacyTooltip(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.pet.yogun_xp_sisesi.contents", BOTTLE_COUNT)
            .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.pet.yogun_xp_sisesi.use")
            .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.pet.yogun_xp_sisesi.mending")
            .withStyle(ChatFormatting.DARK_GRAY));
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                          java.util.function.Consumer<Component> builder, TooltipFlag flag) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        legacyTooltip(stack, context, lines, flag);
        lines.forEach(builder);
    }
}
