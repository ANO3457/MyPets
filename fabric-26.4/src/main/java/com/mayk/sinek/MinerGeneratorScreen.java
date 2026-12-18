package com.mayk.sinek;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class MinerGeneratorScreen extends CompatScreen {
    private CompoundTag data;private int ticks;
    MinerGeneratorScreen(CompoundTag value) {super(PetText.message("ui.pet.tas_jeneratoru"));data=value;}
    int entityId(){return data.getIntOr("EntityId", 0);}
    void update(CompoundTag value){data=value;rebuildWidgets();}
    private int top(){return Math.max(0,(height-238)/2);}
    @Override protected void init() {
        int left=width/2-148,top=top();
        var toggle=Button.builder((data.getBooleanOr("StoneGenerator", false) ? PetText.message("ui.pet.normal_kaziya_don") : PetText.message("ui.pet.tas_jeneratoru_moduna_gec")),b->action("toggle")).bounds(left,top+158,296,20).build();toggle.active=data.getBooleanOr("GeneratorUnlocked", false);addRenderableWidget(toggle);
        addRenderableWidget(Button.builder(PetText.message("ui.pet.yol_hafizasini_sifirla"),b->action("reset_paths")).bounds(left,top+182,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.envanter"),b->{var p=FriendlyByteBufs.create();p.writeVarInt(entityId());p.writeUtf("inventory");p.writeUtf("");PetClientPayloads.send(PetPackets.ACTION,p);}).bounds(left+152,top+182,144,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.geri"),b->PetClientPayloads.send(PetRosterPackets.REQUEST,FriendlyByteBufs.create())).bounds(left+98,top+210,100,20).build());
    }
    private void action(String action){var p=FriendlyByteBufs.create();p.writeUUID(PetCompat.getUUID(data, "Id"));p.writeUtf("stone:"+action);PetClientPayloads.send(PetRosterPackets.ACTION,p);}
    @Override public void tick(){super.tick();if(++ticks%20==0)action("refresh");}
    @Override public void render(GuiGraphics g,int x,int y,float delta) {
        renderBackground(g, x, y, delta);int left=width/2-148,top=top();PetUiTheme.panel(g,left-8,top,312,238,PetKind.MINER.id);
        g.drawCenteredString(font,PetText.ui("ui.pet.madenci_tas_jeneratoru"),width/2,top+8,0xFFFFFF);
        String[] lines={PetText.ui("ui.pet.kilit_normal_altin_elma_5", data.getIntOr("GeneratorApples", 0), ((data.getBooleanOr("GeneratorUnlocked", false) ? PetText.ui("ui.pet.acildi") : ""))),
            PetText.ui("ui.pet.elmalari_elinde_tutup_kendi_madencine_sag_tikla"),PetText.ui("ui.pet.mod_deger", (data.getBooleanOr("StoneGenerator", false) ? PetText.ui("ui.pet.tas_jeneratoru") : PetText.ui("ui.pet.normal_kazi"))),
            PetText.ui("ui.pet.durum", PetText.label(data.getStringOr("Status", ""))),PetText.ui("ui.pet.toplanan_tas", data.getLongOr("GeneratorCollected", 0L)),PetText.ui("ui.pet.tas_cikisi_sayisi", data.getIntOr("GeneratorOutputs", 0)),
            PetText.ui("ui.pet.alan", PetText.label(data.getStringOr("Area", ""))),PetText.ui("ui.pet.sandik", PetText.label(data.getStringOr("Chest", ""))),
            PetText.ui("ui.pet.su_lav_duzenegini_kur_alan_asasiyla_alani"),PetText.ui("ui.pet.mod_degisince_alani_yeniden_sec_sandik_korunur")};
        for(int i=0;i<lines.length;i++)g.drawString(font,font.plainSubstrByWidth(lines[i],296),left,top+28+i*13,i%2==0?0xFFD899:0xE7ECEF);
        super.render(g,x,y,delta);
    }
    @Override public boolean isPauseScreen(){return false;}
}
