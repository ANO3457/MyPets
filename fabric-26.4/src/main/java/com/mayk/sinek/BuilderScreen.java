package com.mayk.sinek;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class BuilderScreen extends CompatScreen {
    private CompoundTag data;private int ticks;
    BuilderScreen(CompoundTag data) {super(Component.literal(PetText.label(data.getStringOr("Name", ""))));this.data=data;}
    int entityId() {return data.getIntOr("EntityId", 0);}
    void update(CompoundTag value) {boolean rebuild=data.getBooleanOr("WorkEnabled", false)!=value.getBooleanOr("WorkEnabled", false) || data.getBooleanOr("Follow", false)!=value.getBooleanOr("Follow", false);data=value;if(rebuild)rebuildWidgets();}
    private int panelHeight() {return height<270?238:262;}
    private int buttons() {return height<270?124:140;}
    private int spacing() {return height<270?22:24;}
    private int top() {return Math.max(0,(height-panelHeight())/2);}
    @Override protected void init() {
        int left=width/2-148,y=top()+buttons(),gap=spacing();
        addRenderableWidget(Button.builder(PetText.message("ui.pet.i_nsaati_baslat_yeniden_tara"),b->action("start")).bounds(left,y,296,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.blok_sec_degistir"),b->{action("select");minecraft.gui.setScreen(null);}).bounds(left,y+gap,144,20).build());
        addRenderableWidget(Button.builder(data.getBooleanOr("WorkEnabled", false)?PetText.message("ui.pet.duraklat"):PetText.message("ui.pet.devam_et"),b->action(data.getBooleanOr("WorkEnabled", false)?"pause":"resume")).bounds(left+152,y+gap,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.envanter"),b->normal("inventory")).bounds(left,y+2*gap,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.alan_gorevi_sifirla"),b->minecraft.gui.setScreen(new PetResetScreen(data))).bounds(left+152,y+2*gap,144,20).build());
        addRenderableWidget(Button.builder((data.getBooleanOr("Follow", false) ? PetText.message("ui.pet.takip_acik") : PetText.message("ui.pet.takip_kapali")),b->action("follow")).bounds(left,y+3*gap,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.yanima_cagir"),b->action("call")).bounds(left+152,y+3*gap,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"),b->PetClientPayloads.send(PetRosterPackets.REQUEST,FriendlyByteBufs.create())).bounds(left+98,y+4*gap,100,20).build());
    }
    private void action(String action) {var packet=FriendlyByteBufs.create();packet.writeUUID(PetCompat.getUUID(data, "Id"));packet.writeUtf("builder:"+action);PetClientPayloads.send(PetRosterPackets.ACTION,packet);}
    private void normal(String action) {var packet=FriendlyByteBufs.create();packet.writeVarInt(entityId());packet.writeUtf(action);packet.writeUtf("");PetClientPayloads.send(PetPackets.ACTION,packet);}
    @Override public void tick() {super.tick();if(++ticks%20==0)action("refresh");}
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        renderBackground(g, x, y, delta);int left=width/2-148,top=top();PetUiTheme.panel(g,left-8,top,312,panelHeight(),PetKind.BUILDER.id);
        g.drawCenteredString(font,font.plainSubstrByWidth(PetText.label(data.getStringOr("Name", "")),290),width/2,top+8,0xFFFFFF);
        String[] lines={PetText.ui("ui.pet.ustalik_3_deneyim_tokluk", data.getIntOr("WorkLevel", 0), data.getIntOr("WorkExperience", 0), data.getIntOr("Satiety", 0)),
            PetText.ui("ui.pet.durum", PetText.label(data.getStringOr("Status", ""))),PetText.ui("ui.pet.blok_deger", PetText.label(data.getStringOr("BuilderBlock", ""))),PetText.ui("ui.pet.alan", PetText.label(data.getStringOr("Area", ""))),PetText.ui("ui.pet.sandik", PetText.label(data.getStringOr("Chest", ""))),
            PetText.ui("ui.pet.koyulan_kalan", data.getIntOr("BuilderPlaced", 0), data.getIntOr("BuilderRemaining", 0)),PetText.ui("ui.pet.en_cok_blok_sn_tasima", String.format(java.util.Locale.ROOT,"%.1f",20D/Math.max(1,data.getIntOr("BuilderInterval", 0))), data.getIntOr("BuilderCapacity", 0))};
        for(int i=0;i<lines.length;i++)g.drawString(font,font.plainSubstrByWidth(lines[i],296),left,top+27+i*(height<270?13:15),i%2==0?0xFFE1A0:0xF0F0E9);
        if(height>=270)g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.i_nsaatci_asasi_alan_alan_asasi_egil"),296),left,top+128,0xCEB990);
        super.render(g,x,y,delta);
    }
    @Override public boolean isPauseScreen() {return false;}
}
