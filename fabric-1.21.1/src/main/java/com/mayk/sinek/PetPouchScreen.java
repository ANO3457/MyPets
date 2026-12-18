package com.mayk.sinek;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class PetPouchScreen extends Screen {
    private final CompoundTag data;
    PetPouchScreen(CompoundTag data) {super(PetText.message("item.pet.pet_kesesi"));this.data=data;}
    @Override protected void init() {
        int left=width/2-150,top=Math.max(0,(height-244)/2);
        var pets=data.getList("Pets",10);
        for(int i=0;i<pets.size();i++) {
            var row=pets.getCompound(i);
            var button=Button.builder(PetText.message("ui.pet.sec"),b-> {
                var packet=PacketByteBufs.create();packet.writeBoolean(data.getBoolean("Offhand"));
                packet.writeUUID(data.getUUID("Bag"));packet.writeUUID(row.getUUID("Id"));
                PetClientPayloads.send(PetPouchPackets.SELECT,packet);onClose();
            }).bounds(left+235,top+40+i*39,55,20).build();
            button.active=row.getBoolean("Allowed");addRenderableWidget(button);
        }
        addRenderableWidget(Button.builder(PetText.message("ui.pet.kapat"),b->onClose()).bounds(width/2-40,top+216,80,20).build());
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float delta) {
        renderBackground(g, mouseX, mouseY, delta);int left=width/2-150,top=Math.max(0,(height-244)/2);
        g.fill(left-8,top,left+308,top+242,0xEE29231E);
        g.drawCenteredString(font,title,width/2,top+12,0xFFE3B0);
        var pets=data.getList("Pets",10);
        g.drawString(font,PetText.ui("ui.pet.kese_sayisi", pets.size()),left+8,top+27,0xC4DFA0);
        for(int i=0;i<4;i++) {
            int y=top+40+i*39;g.fill(left+4,y-2,left+230,y+32,0xFF42382C);
            if(i>=pets.size()) {g.drawString(font,PetText.ui("ui.pet.bos_yuva"),left+12,y+9,0x9A9185);continue;}
            var row=pets.getCompound(i);
            g.drawString(font,font.plainSubstrByWidth(PetText.label(row.getString("Name")),210),left+12,y+2,0xFFFFFF);
            g.drawString(font,Component.translatable("entity.pet."+row.getString("Kind")),left+12,y+15,0xCEBD9A);
            g.drawString(font,((row.getBoolean("Wild") ? PetText.ui("ui.pet.vahsi") : PetText.ui("ui.pet.tokluk_deger", row.getInt("Satiety")))),left+164,y+15,0xBBD7A4);
        }
        g.drawCenteredString(font,PetText.ui("ui.pet.sec_menuyu_kapat_guvenli_bir_bloga_sag"),width/2,top+203,0xC7BEAD);
        super.render(g,mouseX,mouseY,delta);
    }
    @Override public boolean isPauseScreen() {return false;}
}
