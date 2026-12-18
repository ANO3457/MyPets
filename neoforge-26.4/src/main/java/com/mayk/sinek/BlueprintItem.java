package com.mayk.sinek;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

final class BlueprintItem extends Item {
    BlueprintItem(Properties settings) {super(settings);}
    @Override public InteractionResult use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(player instanceof net.minecraft.server.level.ServerPlayer owner)CopierPackets.openSheet(owner,stack,hand);
        return InteractionResult.SUCCESS;
    }
    private void legacyTooltip(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var tag=PetItemData.nullable(stack);
        if(tag==null || !tag.contains("Blueprint")) {lines.add(PetText.message("text.pet.kopyaci_menusunde_alan_sec_iki_koseden_sonra"));return;}
        var data=tag.getCompoundOrEmpty("Blueprint");lines.add(Component.literal(data.getIntOr("Width", 0)+" × "+data.getIntOr("Height", 0)+" × "+data.getIntOr("Depth", 0)));
        var bill=data.getListOrEmpty("Materials");for(int i=0;i<Math.min(5,bill.size());i++){var row=bill.getCompoundOrEmpty(i);var id=net.minecraft.resources.Identifier.tryParse(row.getStringOr("Item", ""));if(id!=null)lines.add(Component.literal(row.getIntOr("Count", 0)+" × ").append(net.minecraft.network.chat.Component.translatable(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id).getDescriptionId())));}
        lines.add(PetText.message("text.pet.sag_tik_sema_ve_malzemeler_pete_tikla"));
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                          java.util.function.Consumer<Component> builder, TooltipFlag flag) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        legacyTooltip(stack, context, lines, flag);
        lines.forEach(builder);
    }
}
