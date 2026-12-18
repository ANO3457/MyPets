package com.mayk.sinek;

import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.fabricmc.fabric.api.networking.v1.FriendlyByteBufs;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

final class BlueprintScreen extends CompatScreen {
    private final CompoundTag data;private EditBox name;private int page;
    BlueprintScreen(CompoundTag data){super(PetText.message("ui.pet.yapi_semasi"));this.data=data;}
    private int top(){return Math.max(0,(height-232)/2);}
    @Override protected void init(){int x=width/2-166,y=top();
        name=new EditBox(font,x+8,y+25,230,20,PetText.message("ui.pet.sema_adi"));name.setMaxLength(40);name.setValue(data.getStringOr("Name", ""));addRenderableWidget(name);
        addRenderableWidget(Button.builder(PetText.message("ui.pet.kaydet"),b->{var p=FriendlyByteBufs.create();p.writeBoolean(data.getBooleanOr("Offhand", false));p.writeUUID(PetCompat.getUUID(data, "SheetId"));p.writeUtf(name.getValue(),40);PetClientPayloads.send(CopierPackets.RENAME,p);}).bounds(x+244,y+25,80,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.onceki"),b->{page=Math.max(0,page-1);}).bounds(x+8,y+184,80,20).build());
        addRenderableWidget(Button.builder(PetText.message("ui.pet.sonraki"),b->{if((page+1)*6<data.getCompoundOrEmpty("Blueprint").getListOrEmpty("Materials").size())page++;}).bounds(x+244,y+184,80,20).build());
        var reset=addRenderableWidget(Button.builder(PetText.message("ui.pet.semayi_sifirla"),b->BlueprintChoiceScreen.send("reset_request",new java.util.UUID(0,0),PetCompat.getUUID(data, "SheetId"),data.getBooleanOr("Offhand", false))).bounds(x+8,y+208,154,20).build());reset.active=data.contains("Blueprint");
        addRenderableWidget(Button.builder(PetText.message("ui.pet.kapat"),b->onClose()).bounds(x+170,y+208,154,20).build());
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta){renderBackground(g, mx, my, delta);int x=width/2-166,y=top();PetUiTheme.panel(g,x,y,332,232,PetKind.COPIER.id);g.drawCenteredString(font,PetText.ui("ui.pet.yapi_semasi_e7d99998"),width/2,y+8,0xFFFFFF);
        var bp=data.getCompoundOrEmpty("Blueprint");g.drawString(font,(bp.isEmpty() ? PetText.ui("ui.pet.kopyaci_menusunden_alan_sec_ile_kaydet") : PetText.ui("ui.pet.malzeme_listesi", bp.getIntOr("Width", 0), bp.getIntOr("Height", 0), bp.getIntOr("Depth", 0))),x+8,y+54,0x7FE9DF);
        var bill=bp.getListOrEmpty("Materials");for(int i=page*6;i<Math.min(bill.size(),page*6+6);i++){var row=bill.getCompoundOrEmpty(i);var id=net.minecraft.resources.Identifier.tryParse(row.getStringOr("Item", ""));String text=row.getIntOr("Count", 0)+" × "+(id==null?"?":net.minecraft.network.chat.Component.translatable(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id).getDescriptionId()).getString());g.drawString(font,font.plainSubstrByWidth(text,310),x+8,y+75+(i%6)*17,0xEEE7CE);}
        super.render(g,mx,my,delta);
    }
    @Override public boolean isPauseScreen(){return false;}
}
