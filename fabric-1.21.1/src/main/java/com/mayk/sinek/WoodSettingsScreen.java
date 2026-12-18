package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

final class WoodSettingsScreen extends Screen {
    private CompoundTag data;private int page;private boolean saplings;
    WoodSettingsScreen(CompoundTag data) {super(PetText.message("ui.pet.oduncu_ayarlari"));this.data=data;}
    int entityId() {return data.getInt("EntityId");}
    void update(CompoundTag fresh) {data=fresh;page=Math.min(page,Math.max(0,(data.getList(saplings?"Saplings":"Found",10).size()-1)/3));rebuildWidgets();}
    @Override protected void init() {
        int w=Math.min(380,width-20),left=(width-w)/2,top=Math.max(0,(height-258)/2);
        WoodSettingsView.init(data,left,top,w,page,saplings,this::addRenderableWidget,this::send,()->minecraft.setScreen(new PetScreen(data)),delta->{page+=delta;rebuildWidgets();},()->{saplings=!saplings;page=0;rebuildWidgets();});
    }
    private void send(String action,String key) {var buf=PacketByteBufs.create();buf.writeVarInt(entityId());buf.writeUtf(action);buf.writeUtf(key);PetClientPayloads.send(PetPackets.ACTION,buf);}
    @Override public void render(GuiGraphics graphics,int x,int y,float delta) {renderBackground(graphics, x, y, delta);int w=Math.min(380,width-20);PetUiTheme.panel(graphics,(width-w)/2-6,Math.max(0,(height-258)/2),w+12,Math.min(264,height),PetKind.WOODCUTTER.id);WoodSettingsView.render(data,graphics,font,(width-w)/2,Math.max(0,(height-258)/2),w,page,saplings);super.render(graphics,x,y,delta);}
    @Override public boolean isPauseScreen() {return false;}
}
