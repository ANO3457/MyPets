package com.mayk.sinek;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

final class BlueprintItem extends Item {
    BlueprintItem(Properties settings) {super(settings);}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(player instanceof net.minecraft.server.level.ServerPlayer owner)CopierPackets.openSheet(owner,stack,hand);
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,List<Component> lines,TooltipFlag flag) {
        var tag=PetItemData.nullable(stack);
        if(tag==null || !tag.contains("Blueprint")) {lines.add(PetText.message("text.pet.kopyaci_menusunde_alan_sec_iki_koseden_sonra"));return;}
        var data=tag.getCompound("Blueprint");lines.add(Component.literal(data.getInt("Width")+" × "+data.getInt("Height")+" × "+data.getInt("Depth")));
        var bill=data.getList("Materials",10);for(int i=0;i<Math.min(5,bill.size());i++){var row=bill.getCompound(i);var id=net.minecraft.resources.ResourceLocation.tryParse(row.getString("Item"));if(id!=null)lines.add(Component.literal(row.getInt("Count")+" × ").append(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id).getDescription()));}
        lines.add(PetText.message("text.pet.sag_tik_sema_ve_malzemeler_pete_tikla"));
    }
}
