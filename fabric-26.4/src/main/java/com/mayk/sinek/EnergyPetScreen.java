package com.mayk.sinek;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

public final class EnergyPetScreen extends CompatScreen {
    private CompoundTag data;
    private int ticks;
    public EnergyPetScreen(CompoundTag data) {super(Component.literal(PetText.label(data.getStringOr("Name", ""))));this.data=data;}
    void update(CompoundTag fresh) {boolean changed=data.getBooleanOr("WorkEnabled", false)!=fresh.getBooleanOr("WorkEnabled", false) || data.getBooleanOr("Follow", false)!=fresh.getBooleanOr("Follow", false);data=fresh;if(changed) rebuildWidgets();}
    static String number(long value) {return String.format(java.util.Locale.ROOT,"%,d",value);}
    @Override protected void init() {
        int left=width/2-148,top=Math.max(0,(height-284)/2),actions=height<284?Math.max(158,height-76):177;
        addRenderableWidget(Button.builder((data.getBooleanOr("WorkEnabled", false) ? PetText.message("ui.pet.calismayi_durdur") : PetText.message("ui.pet.calismaya_devam_et")),b->normal("work")).bounds(left,top+actions,144,20).build());
        addRenderableWidget(Button.builder((data.getBooleanOr("Follow", false) ? PetText.message("ui.pet.takip_acik") : PetText.message("ui.pet.takip_kapali")),b->normal("follow")).bounds(left+152,top+actions,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.i_stasyon_ata_degistir"),b->{action("assign");minecraft.gui.setScreen(null);}).bounds(left,top+actions+24,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.atamayi_kaldir"),b->action("unbind")).bounds(left+152,top+actions+24,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.gelistirmeler"),b->action("upgrades")).bounds(left,top+actions+48,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.envanter"),b->normal("inventory")).bounds(left+152,top+actions+48,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"),b->{var packet=FriendlyByteBufs.create();PetClientPayloads.send(PetRosterPackets.REQUEST,packet);}).bounds(height<284?left+252:left+98,height<284?top+5:top+256,height<284?44:100,18).build());
    }
    private void normal(String action) {var packet=FriendlyByteBufs.create();packet.writeVarInt(data.getIntOr("EntityId", 0));packet.writeUtf(action);packet.writeUtf("");PetClientPayloads.send(PetPackets.ACTION,packet);}
    private void action(String action) {var packet=FriendlyByteBufs.create();packet.writeUUID(PetCompat.getUUID(data, "Id"));packet.writeUtf("energy:"+action);PetClientPayloads.send(PetRosterPackets.ACTION,packet);}
    @Override public void tick() {super.tick();if(++ticks%20==0) action("screen_refresh");}
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        renderBackground(g, x, y, delta);int left=width/2-148,top=Math.max(0,(height-284)/2);EnergyStationScreen.panel(g,left-8,top,312,Math.min(284,height));
        g.drawCenteredString(font,font.plainSubstrByWidth(PetText.label(data.getStringOr("Name", "")),230),height<284?left+120:width/2,top+9,0xFFFFFF);
        g.drawString(font,PetText.ui("ui.pet.ustalik_3_gelistirme_3", data.getIntOr("WorkLevel", 0), data.getIntOr("EnergyUpgrade", 0)),left,top+31,0xFFE0A1);
        g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.durum", PetText.label(data.getStringOr("Status", ""))),300),left,top+48,0xFFFFFF);
        g.drawString(font,PetText.ui("ui.pet.i_stasyon", data.getStringOr("EnergyStation", "")),left,top+65,0xCCCCCC);
        g.drawString(font,PetText.ui("ui.pet.depo_fe", number(data.getLongOr("EnergyStored", 0L)), number(data.getIntOr("EnergyCapacity", 0))),left,top+82,0xFFE0A1);
        g.drawString(font,PetText.ui("ui.pet.uretim_fe_t", number(data.getIntOr("EnergyActualProduction", 0)), number(data.getIntOr("EnergyProduction", 0))),left,top+98,0xFFFFFF);
        g.drawString(font,PetText.ui("ui.pet.maks_cikis_fe_t_tokluk", number(data.getIntOr("EnergyOutput", 0)), data.getIntOr("Satiety", 0)),left,top+114,0xC8DBB3);
        g.drawString(font,PetText.ui("ui.pet.kalan_yakit_sn", data.getIntOr("EnergyBurnRemaining", 0)/20, data.getIntOr("EnergyBurnTotal", 0)/20),left,top+130,0xFFE0A1);
        if(height>=284) g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.aktif_yedek", data.getStringOr("EnergyFuel", ""), data.getIntOr("EnergyReserveFuel", 0)),296),left,top+146,0xCCCCCC);
        g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.toplam_uretilen_fe", number(data.getLongOr("EnergyTotalGenerated", 0L))),296),left,top+(height<284?146:162),0xFFE0A1);super.render(g,x,y,delta);
    }
    @Override public boolean isPauseScreen() {return false;}
}
