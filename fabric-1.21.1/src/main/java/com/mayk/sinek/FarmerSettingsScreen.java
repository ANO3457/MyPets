package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

final class FarmerSettingsScreen extends Screen {
    private CompoundTag data;private int page;
    FarmerSettingsScreen(CompoundTag data) {super(PetText.message("ui.pet.ciftci_bitki_ayarlari"));this.data=data;}
    int entityId() {return data.getInt("EntityId");}
    void update(CompoundTag fresh) {data=fresh;page=Math.min(page,Math.max(0,(data.getList("Found",10).size()-1)/4));rebuildWidgets();}
    @Override protected void init() {
        int w=Math.min(440,width-20),left=(width-w)/2,top=Math.max(0,(height-258)/2);
        FarmerSettingsView.init(data,left,top,w,page,this::addRenderableWidget,this::send,()->minecraft.setScreen(new PetScreen(data)),delta->{page+=delta;rebuildWidgets();});
    }
    private void send(String key) {var buf=PacketByteBufs.create();buf.writeVarInt(entityId());buf.writeUtf("priority");buf.writeUtf(key);PetClientPayloads.send(PetPackets.ACTION,buf);}
    @Override public void render(GuiGraphics graphics,int x,int y,float delta) {renderBackground(graphics, x, y, delta);int w=Math.min(440,width-20);PetUiTheme.panel(graphics,(width-w)/2-6,Math.max(0,(height-258)/2),w+12,Math.min(264,height),PetKind.FARMER.id);FarmerSettingsView.render(data,graphics,font,(width-w)/2,Math.max(0,(height-258)/2),w,page);super.render(graphics,x,y,delta);}
    @Override public boolean isPauseScreen() {return false;}
}
