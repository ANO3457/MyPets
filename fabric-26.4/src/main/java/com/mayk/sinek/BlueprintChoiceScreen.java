package com.mayk.sinek;

import java.util.UUID;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

final class BlueprintChoiceScreen extends CompatScreen {
    private final CompoundTag data;private int page;
    BlueprintChoiceScreen(CompoundTag data){super(PetText.message("ui.pet.sema_sec"));this.data=data;}
    static void send(String action,UUID token,UUID id,boolean offhand){var p=FriendlyByteBufs.create();p.writeUtf(action,24);p.writeUUID(token);p.writeUUID(id);p.writeBoolean(offhand);PetClientPayloads.send(CopierPackets.MANAGE,p);}
    static void confirmation(CompoundTag data,boolean reset){
        var client=net.minecraft.client.Minecraft.getInstance();
        client.gui.setScreen(new ConfirmScreen(yes->{
            if(reset){send(yes?"reset_yes":"reset_no",PetCompat.getUUID(data, "Token"),PetCompat.getUUID(data, "Id"),data.getBooleanOr("Offhand", false));client.gui.setScreen(null);}
            else {send(yes?"overwrite":"decline",PetCompat.getUUID(data, "Token"),PetCompat.getUUID(data, "Id"),false);client.gui.setScreen(null);}
        },(reset ? PetText.message("ui.pet.semayi_sifirlamak_istiyor_musun") : PetText.message("ui.pet.onceki_yapinin_uzerine_yazilsin_mi")),PetText.message("ui.pet.icindeki_kayit_silinecek", data.getStringOr("Name", ""), ((reset ? PetText.message("ui.pet.sema_bosalacak") : PetText.message("ui.pet.sectigin_yeni_yapi_kaydedilecek")))),PetText.message("ui.pet.evet_onayliyorum"),(reset ? PetText.message("ui.pet.vazgec") : PetText.message("ui.pet.baska_sema_sec"))){
            @Override public void onClose(){if(reset){send("reset_no",PetCompat.getUUID(data, "Token"),PetCompat.getUUID(data, "Id"),false);client.gui.setScreen(null);}else {send("decline",PetCompat.getUUID(data, "Token"),PetCompat.getUUID(data, "Id"),false);client.gui.setScreen(null);}}
        });
    }
    private int top(){return Math.max(0,(height-232)/2);}
    @Override protected void init(){int x=width/2-166,y=top();var list=data.getListOrEmpty("Sheets");
        for(int i=page*6;i<Math.min(list.size(),page*6+6);i++){var row=list.getCompoundOrEmpty(i);String label=((row.getBooleanOr("Filled", false) ? PetText.ui("ui.pet.dolu_prefix") : PetText.ui("ui.pet.bos")))+row.getStringOr("Name", "");addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(label,304)),b->send("choose",PetCompat.getUUID(data, "Token"),PetCompat.getUUID(row, "Id"),false)).bounds(x+8,y+46+(i%6)*24,316,20).build());}
        addRenderableWidget(Button.builder(Component.literal("<"),b->{page=Math.max(0,page-1);rebuildWidgets();}).bounds(x+8,y+204,40,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.i_ptal_kaydetme"),b->onClose()).bounds(x+66,y+204,200,20).build());
        addRenderableWidget(Button.builder(Component.literal(">"),b->{if((page+1)*6<list.size())page++;rebuildWidgets();}).bounds(x+284,y+204,40,20).build());
    }
    @Override public void onClose(){send("discard",PetCompat.getUUID(data, "Token"),new UUID(0,0),false);super.onClose();}
    @Override public void render(GuiGraphics g,int mx,int my,float delta){renderBackground(g, mx, my, delta);int x=width/2-166,y=top();PetUiTheme.panel(g,x,y,332,232,PetKind.COPIER.id);g.drawCenteredString(font,PetText.ui("ui.pet.yapiyi_hangi_semaya_kaydedeli_m"),width/2,y+10,0xFFFFFF);g.drawCenteredString(font,PetText.ui("ui.pet.dolu_semalar_icin_ayrica_onay_istenir"),width/2,y+28,0x7FE9DF);super.render(g,mx,my,delta);}
    @Override public boolean isPauseScreen(){return false;}
}
