package com.mayk.sinek;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

final class PetPouchPackets {
    static final ResourceLocation OPEN=Sinek.id("pouch_open"),SELECT=Sinek.id("pouch_select");
    static void register() {
        ServerPlayNetworking.registerGlobalReceiver(SELECT,(server,player,handler,buf,sender)-> {
            boolean offhand=buf.readBoolean();var bag=buf.readUUID();var pet=buf.readUUID();
            server.execute(()-> {
                InteractionHand hand=offhand?InteractionHand.OFF_HAND:InteractionHand.MAIN_HAND;
                var stack=player.getItemInHand(hand);
                if(!stack.is(Sinek.PET_POUCH) || !PetPouchItem.bagId(stack).equals(bag)) return;
                var row=PetPouchData.get(server).pets(bag).stream().filter(p->p.getCompound("Entity").getUUID("UUID").equals(pet)).findFirst().orElse(null);
                if(row==null) return;
                var saved=row.getCompound("Entity");
                if(saved.hasUUID("Owner") && !saved.getUUID("Owner").equals(player.getUUID())) {WorkFeedback.error(player,PetText.message("feedback.pet.bu_pet_baska_oyuncuya_ait"));return;}
                stack.getOrCreateTag().putUUID("SelectedPet",pet);
                WorkFeedback.success(player,PetText.message("feedback.pet.secildi_guvenli_bir_yere_sag_tikla", PetText.text(row.getString("Name"))));
            });
        });
    }
    static void open(ServerPlayer player,InteractionHand hand) {
        var stack=player.getItemInHand(hand);
        if(!stack.is(Sinek.PET_POUCH)) return;
        var bag=PetPouchItem.bagId(stack);
        CompoundTag data=new CompoundTag();data.putUUID("Bag",bag);data.putBoolean("Offhand",hand==InteractionHand.OFF_HAND);
        ListTag rows=new ListTag();
        for(var stored:PetPouchData.get(player.server).pets(bag)) {
            var saved=stored.getCompound("Entity");
            CompoundTag row=new CompoundTag();row.putUUID("Id",saved.getUUID("UUID"));
            row.putString("Name",stored.getString("Name"));row.putString("Kind",stored.getString("Kind"));
            row.putInt("Satiety",saved.contains("Satiety")?saved.getInt("Satiety"):100);
            row.putBoolean("Wild",!saved.hasUUID("Owner"));
            row.putBoolean("Allowed",!saved.hasUUID("Owner") || saved.getUUID("Owner").equals(player.getUUID()));
            rows.add(row);
        }
        data.put("Pets",rows);var packet=PacketByteBufs.create();packet.writeNbt(data);
        ServerPlayNetworking.send(player,OPEN,packet);
    }
}
