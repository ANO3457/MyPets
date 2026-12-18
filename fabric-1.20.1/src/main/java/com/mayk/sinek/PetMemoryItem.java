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

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = stack.getTag();
        tooltip.add(Component.translatable("item.pet.hafiza.source").withStyle(ChatFormatting.GRAY));
        if (tag == null || tag.getString("Kind").isEmpty())
            tooltip.add(Component.translatable("item.pet.hafiza.empty").withStyle(ChatFormatting.DARK_GRAY));
        if (tag != null) {
            String kind = tag.getString("Kind");
            String name = tag.getString("PetName");
            if (!kind.isEmpty()) tooltip.add(Component.translatable("entity.pet." + kind).withStyle(ChatFormatting.AQUA));
            if (!name.isEmpty()) tooltip.add(Component.literal(name).withStyle(ChatFormatting.GRAY));
        }
    }

    @Override
    public boolean isFireResistant() {
        return true;
    }
}
