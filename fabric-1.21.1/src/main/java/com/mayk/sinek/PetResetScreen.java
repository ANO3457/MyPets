package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

final class PetResetScreen extends Screen {
    private CompoundTag data;
    PetResetScreen(CompoundTag data) {super(PetText.message("ui.pet.pet_gorevini_sifirla"));this.data=data;}
    int entityId() {return data.getInt("EntityId");}
    void update(CompoundTag fresh) {data=fresh;rebuildWidgets();}
    @Override protected void init() {
        int w=Math.min(400,width-20);
        PetResetView.init(data,(width-w)/2,Math.max(0,(height-258)/2),w,this::addRenderableWidget,this::send,()->minecraft.setScreen(data.getString("Kind").equals(PetKind.BUILDER.id)?new BuilderScreen(data):new PetScreen(data)));
    }
    private void send(String action) {var buf=PacketByteBufs.create();buf.writeVarInt(entityId());buf.writeUtf(action);buf.writeUtf("");PetClientPayloads.send(PetPackets.ACTION,buf);}
    @Override public void render(GuiGraphics graphics,int x,int y,float delta) {
        renderBackground(graphics, x, y, delta);int w=Math.min(400,width-20);
        PetUiTheme.panel(graphics,(width-w)/2-6,Math.max(0,(height-258)/2),w+12,Math.min(264,height),data.getString("Kind"));
        PetResetView.render(data,graphics,font,(width-w)/2,Math.max(0,(height-258)/2),w);super.render(graphics,x,y,delta);
    }
    @Override public boolean isPauseScreen() {return false;}
}
