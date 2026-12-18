package com.mayk.sinek;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public class PetMemoryItem extends Item {
    public PetMemoryItem(Properties properties) {
        super(properties);
    }

    private void legacyTooltip(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = PetItemData.nullable(stack);
        tooltip.add(Component.translatable("item.pet.hafiza.source").withStyle(ChatFormatting.GRAY));
        if (tag == null || tag.getStringOr("Kind", "").isEmpty())
            tooltip.add(Component.translatable("item.pet.hafiza.empty").withStyle(ChatFormatting.DARK_GRAY));
        if (tag != null) {
            String kind = tag.getStringOr("Kind", "");
            String name = tag.getStringOr("PetName", "");
            if (!kind.isEmpty()) tooltip.add(Component.translatable("entity.pet." + kind).withStyle(ChatFormatting.AQUA));
            if (!name.isEmpty()) tooltip.add(Component.literal(name).withStyle(ChatFormatting.GRAY));
        }
    }

    
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                          java.util.function.Consumer<Component> builder, TooltipFlag flag) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        legacyTooltip(stack, context, lines, flag);
        lines.forEach(builder);
    }
}
