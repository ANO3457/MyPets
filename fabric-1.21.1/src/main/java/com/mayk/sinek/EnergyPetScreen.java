package com.mayk.sinek;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public final class EnergyPetScreen extends Screen {
    private CompoundTag data;
    private int ticks;
    public EnergyPetScreen(CompoundTag data) {super(Component.literal(PetText.label(data.getString("Name"))));this.data=data;}
    void update(CompoundTag fresh) {boolean changed=data.getBoolean("WorkEnabled")!=fresh.getBoolean("WorkEnabled") || data.getBoolean("Follow")!=fresh.getBoolean("Follow");data=fresh;if(changed) rebuildWidgets();}
    static String number(long value) {return String.format(java.util.Locale.ROOT,"%,d",value);}
    @Override protected void init() {
        int left=width/2-148,top=Math.max(0,(height-284)/2),actions=height<284?Math.max(158,height-76):177;
        addRenderableWidget(Button.builder((data.getBoolean("WorkEnabled") ? PetText.message("ui.pet.calismayi_durdur") : PetText.message("ui.pet.calismaya_devam_et")),b->normal("work")).bounds(left,top+actions,144,20).build());
        addRenderableWidget(Button.builder((data.getBoolean("Follow") ? PetText.message("ui.pet.takip_acik") : PetText.message("ui.pet.takip_kapali")),b->normal("follow")).bounds(left+152,top+actions,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.i_stasyon_ata_degistir"),b->{action("assign");minecraft.setScreen(null);}).bounds(left,top+actions+24,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.atamayi_kaldir"),b->action("unbind")).bounds(left+152,top+actions+24,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.gelistirmeler"),b->action("upgrades")).bounds(left,top+actions+48,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.envanter"),b->normal("inventory")).bounds(left+152,top+actions+48,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"),b->{var packet=PacketByteBufs.create();PetClientPayloads.send(PetRosterPackets.REQUEST,packet);}).bounds(height<284?left+252:left+98,height<284?top+5:top+256,height<284?44:100,18).build());
    }
    private void normal(String action) {var packet=PacketByteBufs.create();packet.writeVarInt(data.getInt("EntityId"));packet.writeUtf(action);packet.writeUtf("");PetClientPayloads.send(PetPackets.ACTION,packet);}
    private void action(String action) {var packet=PacketByteBufs.create();packet.writeUUID(data.getUUID("Id"));packet.writeUtf("energy:"+action);PetClientPayloads.send(PetRosterPackets.ACTION,packet);}
    @Override public void tick() {super.tick();if(++ticks%20==0) action("screen_refresh");}
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        renderBackground(g, x, y, delta);int left=width/2-148,top=Math.max(0,(height-284)/2);EnergyStationScreen.panel(g,left-8,top,312,Math.min(284,height));
        g.drawCenteredString(font,font.plainSubstrByWidth(PetText.label(data.getString("Name")),230),height<284?left+120:width/2,top+9,0xFFFFFF);
        g.drawString(font,PetText.ui("ui.pet.ustalik_3_gelistirme_3", data.getInt("WorkLevel"), data.getInt("EnergyUpgrade")),left,top+31,0xFFE0A1);
        g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.durum", PetText.label(data.getString("Status"))),300),left,top+48,0xFFFFFF);
        g.drawString(font,PetText.ui("ui.pet.i_stasyon", data.getString("EnergyStation")),left,top+65,0xCCCCCC);
        g.drawString(font,PetText.ui("ui.pet.depo_fe", number(data.getLong("EnergyStored")), number(data.getInt("EnergyCapacity"))),left,top+82,0xFFE0A1);
        g.drawString(font,PetText.ui("ui.pet.uretim_fe_t", number(data.getInt("EnergyActualProduction")), number(data.getInt("EnergyProduction"))),left,top+98,0xFFFFFF);
        g.drawString(font,PetText.ui("ui.pet.maks_cikis_fe_t_tokluk", number(data.getInt("EnergyOutput")), data.getInt("Satiety")),left,top+114,0xC8DBB3);
        g.drawString(font,PetText.ui("ui.pet.kalan_yakit_sn", data.getInt("EnergyBurnRemaining")/20, data.getInt("EnergyBurnTotal")/20),left,top+130,0xFFE0A1);
        if(height>=284) g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.aktif_yedek", data.getString("EnergyFuel"), data.getInt("EnergyReserveFuel")),296),left,top+146,0xCCCCCC);
        g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.toplam_uretilen_fe", number(data.getLong("EnergyTotalGenerated"))),296),left,top+(height<284?146:162),0xFFE0A1);super.render(g,x,y,delta);
    }
    @Override public boolean isPauseScreen() {return false;}
}
