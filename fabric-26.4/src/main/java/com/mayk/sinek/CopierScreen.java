package com.mayk.sinek;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;

final class CopierScreen extends CompatScreen {
    private CompoundTag data;private int ticks,page,step=1;private boolean materials;
    CopierScreen(CompoundTag data){super(Component.literal(PetText.label(data.getStringOr("Name", ""))));this.data=data;}
    int entityId(){return data.getIntOr("EntityId", 0);}
    void update(CompoundTag fresh){boolean rebuild=data.getBooleanOr("CopyConfirmed", false)!=fresh.getBooleanOr("CopyConfirmed", false) || data.getBooleanOr("WorkEnabled", false)!=fresh.getBooleanOr("WorkEnabled", false) || data.getBooleanOr("Follow", false)!=fresh.getBooleanOr("Follow", false) || data.getBooleanOr("CopyFinished", false)!=fresh.getBooleanOr("CopyFinished", false);data=fresh;if(rebuild)rebuildWidgets();}
    private int top(){return Math.max(0,(height-236)/2);}
    private void button(String label,int x,int y,int w,Runnable action){addRenderableWidget(Button.builder(Component.literal(label),b->action.run()).bounds(x,y,w,20).build());}
    @Override protected void init(){int x=width/2-174,y=top();
        if(materials){
            button("<",x+8,y+185,30,()->page=Math.max(0,page-1));button(">",x+310,y+185,30,()->{if((page+1)*7<data.getListOrEmpty("CopyMaterials").size())page++;});
            button(PetText.ui("ui.pet.semayi_cikar"),x+8,y+212,105,()->action("detach",""));button(PetText.ui("ui.pet.geri"),x+121,y+212,105,()->{materials=false;rebuildWidgets();});button(data.getBooleanOr("Follow", false)?PetText.ui("ui.pet.takibi_kapat"):PetText.ui("ui.pet.takip_et"),x+235,y+212,105,()->action("follow",""));return;
        }
        button(PetText.ui("ui.pet.alan_sec"),x+252,y+24,88,()->action("select",""));
        boolean locked=data.getBooleanOr("CopyConfirmed", false);
        for(int i=0;i<3;i++){String axis=new String[]{"x","y","z"}[i];int row=y+76+i*22;
            button(axis.toUpperCase()+" −"+step,x+8,row,78,()->{if(!locked)action("move",axis+","+-step);});
            button(axis.toUpperCase()+" +"+step,x+94,row,78,()->{if(!locked)action("move",axis+","+step);});
        }
        button(PetText.ui("ui.pet.yapiyi_yerlestir"),x+180,y+76,160,()->action("wand",""));
        button(PetText.ui("ui.pet.kaydirma", step),x+180,y+98,160,()->{step=step==1?5:step==5?10:1;rebuildWidgets();});
        button(PetText.ui("ui.pet.golge", ((CopierPreview.visible ? PetText.ui("ui.pet.acik") : PetText.ui("ui.pet.kapali")))),x+180,y+120,160,()->{CopierPreview.visible=!CopierPreview.visible;rebuildWidgets();});
        button(PetText.ui("ui.pet.90_sola"),x+8,y+144,162,()->{if(!locked)action("rotate_left","");});button(PetText.ui("ui.pet.90_saga"),x+178,y+144,162,()->{if(!locked)action("rotate_right","");});
        button((locked ? PetText.ui("ui.pet.yerlesimi_duzenle_duraklat") : PetText.ui("ui.pet.onayla_yapiyi_insa_et")),x+8,y+168,246,()->action(locked?"edit":"confirm",""));
        button(PetText.ui("ui.pet.vazgec"),x+260,y+168,80,()->action("cancel",""));
        button(PetText.ui("ui.pet.malzemeler"),x+8,y+190,80,()->{materials=true;rebuildWidgets();});
        button(PetText.ui("ui.pet.semayi_cikar"),x+92,y+190,80,()->action("detach",""));
        button(PetText.ui("ui.pet.sema_cogalt_fcc29f33"),x+176,y+190,80,()->action("duplicate",""));
        button(PetText.ui("ui.pet.envanter"),x+260,y+190,80,()->{var p=FriendlyByteBufs.create();p.writeVarInt(entityId());p.writeUtf("inventory");p.writeUtf("");PetClientPayloads.send(PetPackets.ACTION,p);});
        button(PetText.ui("ui.pet.yanima_cagir"),x+8,y+212,80,()->action("call",""));
        button(data.getBooleanOr("WorkEnabled", false)?PetText.ui("ui.pet.duraklat"):PetText.ui("ui.pet.devam_et"),x+92,y+212,80,()->action(data.getBooleanOr("WorkEnabled", false)?"pause":"resume",""));
        button(data.getBooleanOr("Follow", false)?PetText.ui("ui.pet.takibi_kapat"):PetText.ui("ui.pet.takip_et"),x+176,y+212,80,()->action("follow",""));
        button(PetText.ui("ui.pet.kapat"),x+260,y+212,80,()->onClose());
    }
    private void action(String action,String key){var p=FriendlyByteBufs.create();p.writeUUID(PetCompat.getUUID(data, "Id"));p.writeUtf(action,24);p.writeUtf(key,80);PetClientPayloads.send(CopierPackets.ACTION,p);}
    @Override public void tick(){super.tick();if(++ticks%20==0)action("refresh","");}
    @Override public void render(GuiGraphics g,int mx,int my,float delta){renderBackground(g, mx, my, delta);int x=width/2-174,y=top();PetUiTheme.panel(g,x,y,348,236,PetKind.COPIER.id);g.drawCenteredString(font,PetText.ui("ui.pet.kopyaci_baslik",font.plainSubstrByWidth(PetText.label(data.getStringOr("Name", "")),240)),width/2,y+8,0xFFFFFF);
        if(materials){g.drawString(font,PetText.ui("ui.pet.malzeme_toplam_kalan_sandik"),x+8,y+28,0x7FE9DF);var bill=data.getListOrEmpty("CopyMaterials");for(int i=page*7;i<Math.min(bill.size(),page*7+7);i++){var row=bill.getCompoundOrEmpty(i);int ry=y+47+i%7*18;g.drawString(font,font.plainSubstrByWidth(PetText.label(row.getStringOr("Name", "")),190),x+8,ry,0xF5EACF);g.drawString(font,row.getIntOr("Total", 0)+" / "+row.getIntOr("Need", 0)+" / "+(row.getIntOr("Chest", 0)+row.getIntOr("Carried", 0)),x+208,ry,0x8AD9DC);}}
        else {g.drawString(font,font.plainSubstrByWidth(PetText.ui("ui.pet.takili", PetText.label(data.getStringOr("BlueprintName", ""))),236),x+8,y+30,0xF5EACF);g.drawString(font,font.plainSubstrByWidth(PetText.label(data.getStringOr("Status", "")),332),x+8,y+48,0xEAE7DC);var p=data.getCompoundOrEmpty("CopyOrigin");g.drawString(font,PetText.ui("ui.pet.konum", ((p.isEmpty() ? PetText.ui("ui.pet.secilmedi") : PetPositions.read(p).toShortString())), data.getIntOr("CopyTurns", 0)*90, data.getIntOr("CopyDone", 0), data.getIntOr("CopyUnits", 0)),x+8,y+62,0x7FE9DF);}
        super.render(g,mx,my,delta);
    }
    @Override public boolean isPauseScreen(){return false;}
}
