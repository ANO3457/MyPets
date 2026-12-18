package com.mayk.sinek;

import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

final class CopierPackets {
    static final net.minecraft.resources.Identifier ACTION=Sinek.id("copier_action"),SHEET=Sinek.id("blueprint_open"),RENAME=Sinek.id("blueprint_rename");
    static final net.minecraft.resources.Identifier CHOOSE=Sinek.id("blueprint_choose"),OVERWRITE=Sinek.id("blueprint_overwrite"),SAVED=Sinek.id("blueprint_saved"),MANAGE=Sinek.id("blueprint_manage"),RESET_CONFIRM=Sinek.id("blueprint_reset_confirm"),MODE_STARTED=Sinek.id("copy_mode_started");
    static void send(ServerPlayer player,net.minecraft.resources.Identifier channel,CompoundTag data){var p=FriendlyByteBufs.create();p.writeNbt(data);PetPayloads.send(player,channel,p);}
    static void register() {
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler,server)->{CopySelection.cancel(handler.player);BlueprintReset.clear(handler.player);});
        PetPayloads.receive(MANAGE, (server, player, buf) ->{
            var action=buf.readUtf(24);var token=buf.readUUID();var id=buf.readUUID();boolean offhand=buf.readBoolean();
            server.execute(()->{if(player.isSpectator())return;switch(action){
                case "choose" -> CopySelection.choose(player,token,id,false);
                case "overwrite" -> CopySelection.choose(player,token,id,true);
                case "decline" -> CopySelection.decline(player,token);
                case "discard" -> CopySelection.discard(player,token);
                case "reset_request" -> BlueprintReset.request(player,offhand?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND,id);
                case "reset_yes" -> BlueprintReset.finish(player,token,true);
                case "reset_no" -> BlueprintReset.finish(player,token,false);
                default -> { }
            }});
        });
        PetPayloads.receive(ACTION, (server, player, buf) -> {
            var id=buf.readUUID();var action=buf.readUtf(24);var key=buf.readUtf(80);
            server.execute(()->apply(player,id,action,key));
        });
        PetPayloads.receive(RENAME, (server, player, buf) -> {
            var hand=buf.readBoolean()?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;var id=buf.readUUID();var name=buf.readUtf(40);
            server.execute(()-> {var sheet=player.getItemInHand(hand);if(sheet.is(Sinek.BLUEPRINT) && PetItemData.has(sheet) && PetCompat.hasUUID(PetItemData.nullable(sheet), "SheetId") && PetCompat.getUUID(PetItemData.nullable(sheet), "SheetId").equals(id))sheet.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, (name.strip().isEmpty()?PetText.message("label.pet.yapi_semasi"):net.minecraft.network.chat.Component.literal(name.strip())));});
        });
    }
    static void openSheet(ServerPlayer owner,ItemStack sheet,InteractionHand hand) {
        if(!PetCompat.hasUUID(PetItemData.read(sheet), "SheetId"))PetItemData.edit(sheet, tagData -> PetCompat.putUUID(tagData, "SheetId",UUID.randomUUID()));
        var data=PetItemData.read(sheet).copy();data.putString("Name",sheet.getHoverName().getString());data.putBoolean("Offhand",hand==InteractionHand.OFF_HAND);
        if(data.contains("Blueprint"))try{data.put("Blueprint",BlueprintData.load(data.getCompoundOrEmpty("Blueprint")).save());}catch(IllegalArgumentException ignored){ }
        var packet=FriendlyByteBufs.create();packet.writeNbt(data);PetPayloads.send(owner,SHEET,packet);
    }
    static void roster(ServerPlayer owner,UUID id,String action) {apply(owner,id,action,"");}
    static void apply(ServerPlayer owner,UUID id,String action,String key) {
        if(action.equals("call")) {var result=PetRosterData.get(owner.level().getServer()).summonBuilder(owner,id);if(result.success())WorkFeedback.success(owner,result.message());else WorkFeedback.pending(owner,result.message());return;}
        var pet=PetRosterData.findLoaded(owner.level().getServer(),id);
        if(owner.isSpectator() || pet==null || !pet.isAlive() || pet.kind()!=PetKind.COPIER || !pet.ownedBy(owner) || pet.level()!=owner.level()) {WorkFeedback.error(owner,PetText.message("feedback.pet.kopyaci_ayni_boyutta_yuklu_olmali"));return;}
        var job=pet.copier();
        switch(action) {
            case "duplicate" -> {if(pet.distanceToSqr(owner)<=64D*64)owner.openMenu(new net.minecraft.world.SimpleMenuProvider((sync,inv,p)->new BlueprintCopyMenu(sync,inv,pet),PetText.message("text.pet.sema_cogalt")));else WorkFeedback.error(owner,PetText.message("feedback.pet.sema_cogaltmak_icin_pete_yaklas"));return;}
            case "confirm" -> job.confirm(pet,owner);
            case "pause" -> pet.setWorkEnabled(false);
            case "resume" -> {if(job.confirmed){pet.setFollowing(false);pet.setWorkEnabled(true);}}
            case "follow" -> BuilderWork.toggleFollow(pet);
            case "detach" -> job.detach(pet,owner);
            case "edit" -> job.edit(pet);
            case "cancel" -> job.cancel(pet,owner);
            case "rotate_left", "rotate_right" -> {if(!job.confirmed){if(job.finished)job.edit(pet);job.turns=Math.floorMod(job.turns+(action.equals("rotate_right")?1:-1),4);}}
            case "move" -> {
                if(job.confirmed || job.origin==null)break;
                var parts=key.split(",");if(parts.length!=2)break;
                int amount;try {amount=Integer.parseInt(parts[1]);}catch(NumberFormatException ignored){break;}
                if(Math.abs((long)amount)>10)break;
                var next=switch(parts[0]) {case "x" -> job.origin.offset(amount,0,0);case "y" -> job.origin.offset(0,amount,0);case "z" -> job.origin.offset(0,0,amount);default -> job.origin;};
                if(!owner.level().isOutsideBuildHeight(next) && owner.level().getWorldBorder().isWithinBounds(next) && owner.distanceToSqr(next.getX(),next.getY(),next.getZ())<=256*256){if(job.finished)job.edit(pet);job.origin=next;}
            }
            case "wand", "select" -> {if(CopySelection.begin(owner,pet,action.equals("select")))send(owner,MODE_STARTED,new CompoundTag());return;}
            default -> { }
        }
        if(action.equals("refresh"))PetPackets.refreshEnergy(owner,pet);else PetPackets.open(owner,pet);
    }
}
