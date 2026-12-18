package com.mayk.sinek;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** Identical controls in the direct interaction and P roster screens. */
final class WoodSettingsView {
    static void init(CompoundTag data,int left,int top,int width,int page,boolean saplings,Consumer<Button> add,BiConsumer<String,String> send,Runnable back,IntConsumer turn,Runnable switchTab) {
        add.accept(Button.builder(PetText.message("ui.pet.geri"),b->back.run()).bounds(left,top+27,52,20).build());
        int half=(width-64)/2,level=data.getIntOr("WorkLevel", 0);
        Button planting=Button.builder(level<1?PetText.message("ui.pet.fidan_u1"):PetText.message("ui.pet.fidan_durum", (data.getBooleanOr("PlantSaplings", false) ? PetText.ui("ui.pet.acik") : PetText.ui("ui.pet.kapali"))),b->send.accept("saplings","")).bounds(left+60,top+27,half,20).build();
        planting.active=level>=1;add.accept(planting);
        Button leaves=Button.builder(level<3?PetText.message("ui.pet.yaprak_u3"):PetText.message("ui.pet.yaprak_durum", (data.getBooleanOr("CollectLeaves", false) ? PetText.ui("ui.pet.acik") : PetText.ui("ui.pet.kapali"))),b->send.accept("leaves","")).bounds(left+64+half,top+27,half,20).build();
        leaves.active=level>=3;add.accept(leaves);
        Button cutting=Button.builder((saplings ? PetText.message("ui.pet.agac_kesimi") : PetText.message("ui.pet.agac_kesimi_5b14f868")),b->switchTab.run()).bounds(left,top+51,(width-4)/2,20).build();
        cutting.active=saplings;add.accept(cutting);
        Button seeds=Button.builder(saplings?PetText.message("ui.pet.fidan_dikimi_secili"):PetText.message("ui.pet.fidan_dikimi"),b->switchTab.run()).bounds(left+(width+4)/2,top+51,(width-4)/2,20).build();
        seeds.active=!saplings;add.accept(seeds);
        var rows=data.getListOrEmpty(saplings?"Saplings":"Found");int from=page*3;int buttonWidth=(width-4)/2;
        for(int i=from;i<Math.min(rows.size(),from+3);i++) {
            var row=rows.getCompoundOrEmpty(i);String key=row.getStringOr("Key", "");int y=top+89+(i-from)*43;
            if(saplings) {
                Button seed=Button.builder((level<1 ? PetText.message("ui.pet.dikim_ustalik_1_gerekli") : (row.getBooleanOr("SaplingDisabled", false) ? PetText.message("ui.pet.dikim_kapali") : PetText.message("ui.pet.dikim_acik"))),b->send.accept("sapling_type",key)).bounds(left,y,width,20)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(key))).build();
                seed.active=level>=1;add.accept(seed);
            } else {
                add.accept(Button.builder((row.getBooleanOr("Disabled", false) ? PetText.message("ui.pet.kes_kapali") : PetText.message("ui.pet.kes_acik")),b->send.accept("toggle",key)).bounds(left,y,buttonWidth,20).build());
                add.accept(Button.builder((data.getStringOr("Priority", "").equals(key) ? PetText.message("ui.pet.yalnizca_secili") : PetText.message("ui.pet.yalnizca")),b->send.accept("priority",key)).bounds(left+buttonWidth+4,y,buttonWidth,20).build());
            }
        }
        if(page>0) add.accept(Button.builder(Component.literal("<"),b->turn.accept(-1)).bounds(left,top+216,24,20).build());
        if(from+3<rows.size()) add.accept(Button.builder(Component.literal(">"),b->turn.accept(1)).bounds(left+width-24,top+216,24,20).build());
    }
    static void render(CompoundTag data,GuiGraphics graphics,Font font,int left,int top,int width,int page,boolean saplings) {
        graphics.drawCenteredString(font,PetText.ui("ui.pet.oduncu_ayarlari_3ba67535", PetText.label(data.getStringOr("Name", ""))),left+width/2,top+8,0xFFFFFF);
        var rows=data.getListOrEmpty(saplings?"Saplings":"Found");
        for(int i=page*3;i<Math.min(rows.size(),page*3+3);i++) graphics.drawString(font,font.plainSubstrByWidth(PetScreen.materialName(rows.getCompoundOrEmpty(i).getStringOr("Key", "")),width),left,top+76+(i-page*3)*43,0xE6C86E);
        if(rows.isEmpty()) graphics.drawString(font,(saplings ? PetText.ui("ui.pet.alanina_veya_kendi_sandigina_bir_fidan_koy") : PetText.ui("ui.pet.once_bir_agac_turu_kesfetmeli")),left,top+88,0xAAAAAA);
        int level=data.getIntOr("WorkLevel", 0),efficiency=PetMastery.woodEfficiency(level);
        graphics.drawString(font,PetText.ui("ui.pet.ustalik", (efficiency==0?PetText.ui("ui.pet.kesim_normal_demir_balta"):PetText.ui("ui.pet.kesim_verimlilik", efficiency)), level),left,top+202,0x91DDE8);
        graphics.drawCenteredString(font,(page+1)+"/"+Math.max(1,(rows.size()+2)/3),left+width/2,top+221,0xCCCCCC);
        graphics.drawString(font,(saplings ? PetText.ui("ui.pet.dikim_fidan_turune_gore_en_az_5") : (level>=3 ? PetText.ui("ui.pet.meyve_toplar_fidan_dikimi_ayri_sekmede") : PetText.ui("ui.pet.u3_yerdeki_meyveler_ve_istege_bagli_yaprak"))),left,top+243,0xAAAAAA);
    }
}
