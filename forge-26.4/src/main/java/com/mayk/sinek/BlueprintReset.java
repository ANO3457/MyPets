package com.mayk.sinek;

import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;

final class BlueprintReset {
    private record Pending(UUID token,UUID id,InteractionHand hand,ItemStack before,long expires) { }
    private static final Map<UUID,Pending> pending=new HashMap<>();
    static void clear(ServerPlayer player){pending.remove(player.getUUID());}
    static UUID request(ServerPlayer owner,InteractionHand hand,UUID id) {
        var sheet=owner.getItemInHand(hand);
        if(!sheet.is(Sinek.BLUEPRINT) || !PetItemData.read(sheet).contains("Blueprint") || !CopySelection.sheetId(sheet).equals(id))return null;
        var token=UUID.randomUUID();pending.put(owner.getUUID(),new Pending(token,id,hand,sheet.copy(),owner.level().getGameTime()+1200));
        var data=new CompoundTag();PetCompat.putUUID(data, "Token",token);PetCompat.putUUID(data, "Id",id);data.putBoolean("Offhand",hand==InteractionHand.OFF_HAND);data.putString("Name",sheet.getHoverName().getString());CopierPackets.send(owner,CopierPackets.RESET_CONFIRM,data);return token;
    }
    static boolean finish(ServerPlayer owner,UUID token,boolean yes) {
        var p=pending.get(owner.getUUID());if(p==null || !p.token.equals(token))return false;pending.remove(owner.getUUID());
        var sheet=owner.getItemInHand(p.hand);
        if(!yes || owner.level().getGameTime()>p.expires || !ItemStack.matches(sheet,p.before))return false;
        PetItemData.edit(sheet, tagData -> tagData.remove("Blueprint"));sheet.remove(net.minecraft.core.component.DataComponents.CUSTOM_NAME);PetItemData.edit(sheet, tagData -> PetCompat.putUUID(tagData, "SheetId",UUID.randomUUID()));
        CopierPackets.openSheet(owner,sheet,p.hand);WorkFeedback.success(owner,PetText.message("feedback.pet.sema_sifirlandi"));return true;
    }
}
