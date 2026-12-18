package com.mayk.sinek;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public class SinirHaritasiItem extends Item {
    public SinirHaritasiItem(Properties properties) {
        super(properties);
    }

    private void legacyTooltip(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.pet.sinir_haritasi.line1").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.pet.sinir_haritasi.line2").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.pet.sinir_haritasi.line3").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.pet.sinir_haritasi.source").withStyle(ChatFormatting.DARK_AQUA));
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                          java.util.function.Consumer<Component> builder, TooltipFlag flag) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        legacyTooltip(stack, context, lines, flag);
        lines.forEach(builder);
    }
}
