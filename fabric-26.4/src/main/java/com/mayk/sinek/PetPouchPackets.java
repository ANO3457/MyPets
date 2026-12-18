package com.mayk.sinek;

import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

final class PetPouchPackets {
    static final Identifier OPEN=Sinek.id("pouch_open"),SELECT=Sinek.id("pouch_select");
    static void register() {
        PetPayloads.receive(SELECT, (server, player, buf) -> {
            boolean offhand=buf.readBoolean();var bag=buf.readUUID();var pet=buf.readUUID();
            server.execute(()-> {
                InteractionHand hand=offhand?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
                var stack=player.getItemInHand(hand);
                if(!stack.is(Sinek.PET_POUCH) || !PetPouchItem.bagId(stack).equals(bag)) return;
                var row=PetPouchData.get(server).pets(bag).stream().filter(p->PetCompat.getUUID(p.getCompoundOrEmpty("Entity"), "UUID").equals(pet)).findFirst().orElse(null);
                if(row==null) return;
                var saved=row.getCompoundOrEmpty("Entity");
                if(PetCompat.hasUUID(saved, "Owner") && !PetCompat.getUUID(saved, "Owner").equals(player.getUUID())) {WorkFeedback.error(player,PetText.message("feedback.pet.bu_pet_baska_oyuncuya_ait"));return;}
                PetItemData.edit(stack, tagData -> PetCompat.putUUID(tagData, "SelectedPet",pet));
                WorkFeedback.success(player,PetText.message("feedback.pet.secildi_guvenli_bir_yere_sag_tikla", PetText.text(row.getStringOr("Name", ""))));
            });
        });
    }
    static void open(ServerPlayer player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(!stack.is(Sinek.PET_POUCH)) return;
        var bag=PetPouchItem.bagId(stack);
        CompoundTag data=new CompoundTag();PetCompat.putUUID(data, "Bag",bag);data.putBoolean("Offhand",hand==InteractionHand.OFF_HAND);
        ListTag rows=new ListTag();
        for(var stored:PetPouchData.get(player.level().getServer()).pets(bag)) {
            var saved=stored.getCompoundOrEmpty("Entity");
            CompoundTag row=new CompoundTag();PetCompat.putUUID(row, "Id",PetCompat.getUUID(saved, "UUID"));
            row.putString("Name",stored.getStringOr("Name", ""));row.putString("Kind",stored.getStringOr("Kind", ""));
            row.putInt("Satiety",saved.contains("Satiety")?saved.getIntOr("Satiety", 0):100);
            row.putBoolean("Wild",!PetCompat.hasUUID(saved, "Owner"));
            row.putBoolean("Allowed",!PetCompat.hasUUID(saved, "Owner") || PetCompat.getUUID(saved, "Owner").equals(player.getUUID()));
            rows.add(row);
        }
        data.put("Pets",rows);var packet=FriendlyByteBufs.create();packet.writeNbt(data);
        PetPayloads.send(player,OPEN,packet);
    }
}
