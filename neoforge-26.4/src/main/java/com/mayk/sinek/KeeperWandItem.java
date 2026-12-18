package com.mayk.sinek;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;

public final class KeeperWandItem extends Item {
    public KeeperWandItem(Properties properties) {super(properties);}
    static InteractionResult bind(PetEntity pet, Player player, ItemStack stack) {
        if(!pet.ownedBy(player)) return InteractionResult.PASS;
        if(player instanceof ServerPlayer owner) {
            if(pet.kind()!=PetKind.LOADER) WorkFeedback.error(owner,PetText.message("feedback.pet.bekci_asasi_yalniz_bolge_bekcisi_ni_secer"));
            else {PetItemData.edit(stack, tagData -> PetCompat.putUUID(tagData, "Pet",pet.getUUID()));PetItemData.edit(stack, tagData -> tagData.putString("Dimension",pet.level().dimension().identifier().toString()));WorkFeedback.success(owner,PetText.message("feedback.pet.bolge_bekcisi_secildi_chunk_icindeki_bir_bloga"));}
        }
        return InteractionResult.SUCCESS;
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        if(context.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if(!(context.getPlayer() instanceof ServerPlayer owner)) return InteractionResult.PASS;
        var tag=PetItemData.nullable(context.getItemInHand());
        if(tag==null || !PetCompat.hasUUID(tag, "Pet")) {WorkFeedback.error(owner,PetText.message("feedback.pet.once_asayla_kendi_bolge_bekcisi_ne_sag"));return InteractionResult.CONSUME;}
        PetEntity pet=PetRosterData.findLoaded(owner.level().getServer(),PetCompat.getUUID(tag, "Pet"));
        if(pet==null || pet.kind()!=PetKind.LOADER || !pet.ownedBy(owner) || pet.level()!=context.getLevel()) {WorkFeedback.error(owner,PetText.message("feedback.pet.secili_bekci_bu_boyutta_yuklu_degil_veya"));return InteractionResult.CONSUME;}
        ChunkPos chunk=PetCompat.chunk(context.getClickedPos());boolean remove=pet.keeper().chunks.contains(chunk.pack());
        String error=pet.keeper().select(pet,context.getClickedPos());
        if(error==null) PetRosterPackets.sendKeeperRegion(owner,pet);
        if(error!=null) WorkFeedback.error(owner,error);
        else WorkFeedback.success(owner,"Chunk "+chunk.x()+", "+chunk.z()+(remove?" kaldırıldı":" seçildi")+" ("+pet.keeper().chunks.size()+"/"+pet.keeper().capacity()+")");
        return InteractionResult.CONSUME;
    }
    private void legacyTooltip(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(PetText.message("text.pet.bekciye_sag_tik_chunk_sec_kaldir"));
        lines.add(PetText.message("text.pet.chunk_lar_kenardan_bagli_ve_3_3"));
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display,
                                          java.util.function.Consumer<Component> builder, TooltipFlag flag) {
        java.util.List<Component> lines = new java.util.ArrayList<>();
        legacyTooltip(stack, context, lines, flag);
        lines.forEach(builder);
    }
}
