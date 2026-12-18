package com.mayk.sinek;

import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

final class FarmerSettingsView {
    static void init(CompoundTag data,int left,int top,int width,int page,Consumer<Button> add,Consumer<String> select,Runnable back,IntConsumer turn) {
        add.accept(Button.builder(PetText.message("ui.pet.geri"),b->back.run()).bounds(left,top+27,55,20).build());
        var rows=data.getListOrEmpty("Found");
        for(int i=page*4;i<Math.min(rows.size(),page*4+4);i++) {
            String key=rows.getCompoundOrEmpty(i).getStringOr("Key", "");
            add.accept(Button.builder((key.equals(data.getStringOr("Priority", "")) ? PetText.message("ui.pet.oncelikli") : PetText.message("ui.pet.oncelik_ver")),b->select.accept(key)).bounds(left+width-100,top+83+(i-page*4)*31,100,20).build());
        }
        if(page>0) add.accept(Button.builder(Component.literal("<"),b->turn.accept(-1)).bounds(left,top+215,24,20).build());
        if((page+1)*4<rows.size()) add.accept(Button.builder(Component.literal(">"),b->turn.accept(1)).bounds(left+width-24,top+215,24,20).build());
    }
    static void render(CompoundTag data,GuiGraphics graphics,Font font,int left,int top,int width,int page) {
        graphics.drawCenteredString(font,PetText.ui("ui.pet.bitki_onceligi", PetText.label(data.getStringOr("Name", ""))),left+width/2,top+8,0xFFFFFF);
        graphics.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.oncelik", (data.getStringOr("Priority", "").isEmpty()?PetText.ui("ui.pet.none"):name(data.getStringOr("Priority", "")))),width-65),left+63,top+33,0xE6C86E);
        graphics.drawString(font,PetText.ui("ui.pet.secilen_bitkinin_hasadi_ve_kemik_tozu_kullanimi"),left,top+55,0xBBBBBB);
        graphics.drawString(font,PetText.ui("ui.pet.tekrar_secmek_onceligi_kaldirir_diger_ekinler_de"),left,top+67,0xBBBBBB);
        var rows=data.getListOrEmpty("Found");
        for(int i=page*4;i<Math.min(rows.size(),page*4+4);i++) graphics.drawString(font,font.plainSubstrByWidth(name(rows.getCompoundOrEmpty(i).getStringOr("Key", "")),width-107),left,top+89+(i-page*4)*31,0xE6E6E6);
        if(rows.isEmpty()) graphics.drawString(font,PetText.ui("ui.pet.alan_secince_yuklu_bitkileri_tarayip_tanir"),left,top+90,0xAAAAAA);
        graphics.drawCenteredString(font,(page+1)+"/"+Math.max(1,(rows.size()+3)/4),left+width/2,top+221,0xCCCCCC);
        graphics.drawString(font,PetText.ui("ui.pet.mod_ekinleri_meyve_calilari_ve_sarmasiklar_taninir"),left,top+244,0xAAAAAA);
    }
    static String name(String key) {
        String id=switch(key) {case "wheat"->"minecraft:wheat";case "carrots"->"minecraft:carrots";case "potatoes"->"minecraft:potatoes";case "beetroots"->"minecraft:beetroots";case "pumpkins"->"minecraft:pumpkin";case "melons"->"minecraft:melon";default->key;};
        var location=net.minecraft.resources.Identifier.tryParse(id);
        return location!=null && net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(location)?net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(location).getName().getString():key;
    }
}
