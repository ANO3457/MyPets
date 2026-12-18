package com.mayk.sinek;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class BuilderScreen extends Screen {
    private CompoundTag data;private int ticks;
    BuilderScreen(CompoundTag data) {super(Component.literal(PetText.label(data.getString("Name"))));this.data=data;}
    int entityId() {return data.getInt("EntityId");}
    void update(CompoundTag value) {boolean rebuild=data.getBoolean("WorkEnabled")!=value.getBoolean("WorkEnabled") || data.getBoolean("Follow")!=value.getBoolean("Follow");data=value;if(rebuild)rebuildWidgets();}
    private int panelHeight() {return height<270?238:262;}
    private int buttons() {return height<270?124:140;}
    private int spacing() {return height<270?22:24;}
    private int top() {return Math.max(0,(height-panelHeight())/2);}
    @Override protected void init() {
        int left=width/2-148,y=top()+buttons(),gap=spacing();
        addRenderableWidget(Button.builder(PetText.message("ui.pet.i_nsaati_baslat_yeniden_tara"),b->action("start")).bounds(left,y,296,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.blok_sec_degistir"),b->{action("select");minecraft.setScreen(null);}).bounds(left,y+gap,144,20).build());
        addRenderableWidget(Button.builder(data.getBoolean("WorkEnabled")?PetText.message("ui.pet.duraklat"):PetText.message("ui.pet.devam_et"),b->action(data.getBoolean("WorkEnabled")?"pause":"resume")).bounds(left+152,y+gap,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.envanter"),b->normal("inventory")).bounds(left,y+2*gap,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.alan_gorevi_sifirla"),b->minecraft.setScreen(new PetResetScreen(data))).bounds(left+152,y+2*gap,144,20).build());
        addRenderableWidget(Button.builder((data.getBoolean("Follow") ? PetText.message("ui.pet.takip_acik") : PetText.message("ui.pet.takip_kapali")),b->action("follow")).bounds(left,y+3*gap,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.yanima_cagir"),b->action("call")).bounds(left+152,y+3*gap,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"),b->PetClientPayloads.send(PetRosterPackets.REQUEST,PacketByteBufs.create())).bounds(left+98,y+4*gap,100,20).build());
    }
    private void action(String action) {var packet=PacketByteBufs.create();packet.writeUUID(data.getUUID("Id"));packet.writeUtf("builder:"+action);PetClientPayloads.send(PetRosterPackets.ACTION,packet);}
    private void normal(String action) {var packet=PacketByteBufs.create();packet.writeVarInt(entityId());packet.writeUtf(action);packet.writeUtf("");PetClientPayloads.send(PetPackets.ACTION,packet);}
    @Override public void tick() {super.tick();if(++ticks%20==0)action("refresh");}
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        renderBackground(g, x, y, delta);int left=width/2-148,top=top();PetUiTheme.panel(g,left-8,top,312,panelHeight(),PetKind.BUILDER.id);
        g.drawCenteredString(font,font.plainSubstrByWidth(PetText.label(data.getString("Name")),290),width/2,top+8,0xFFFFFF);
        String[] lines={PetText.ui("ui.pet.ustalik_3_deneyim_tokluk", data.getInt("WorkLevel"), data.getInt("WorkExperience"), data.getInt("Satiety")),
            PetText.ui("ui.pet.durum", PetText.label(data.getString("Status"))),PetText.ui("ui.pet.blok_deger", PetText.label(data.getString("BuilderBlock"))),PetText.ui("ui.pet.alan", PetText.label(data.getString("Area"))),PetText.ui("ui.pet.sandik", PetText.label(data.getString("Chest"))),
            PetText.ui("ui.pet.koyulan_kalan", data.getInt("BuilderPlaced"), data.getInt("BuilderRemaining")),PetText.ui("ui.pet.en_cok_blok_sn_tasima", String.format(java.util.Locale.ROOT,"%.1f",20D/Math.max(1,data.getInt("BuilderInterval"))), data.getInt("BuilderCapacity"))};
        for(int i=0;i<lines.length;i++)g.drawString(font,font.plainSubstrByWidth(lines[i],296),left,top+27+i*(height<270?13:15),i%2==0?0xFFE1A0:0xF0F0E9);
        if(height>=270)g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.i_nsaatci_asasi_alan_alan_asasi_egil"),296),left,top+128,0xCEB990);
        super.render(g,x,y,delta);
    }
    @Override public boolean isPauseScreen() {return false;}
}
