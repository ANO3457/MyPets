package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class BlueprintCopyScreen extends AbstractContainerScreen<BlueprintCopyMenu> {
    private Button copy;
    public BlueprintCopyScreen(BlueprintCopyMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=216;imageHeight=196;}
    @Override protected void init(){super.init();copy=addRenderableWidget(Button.builder(PetText.message("ui.pet.cogalt"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0)).bounds(leftPos+58,topPos+77,100,20).build());}
    @Override protected void renderBg(GuiGraphics g,float delta,int x,int y){PetUiTheme.panel(g,leftPos,topPos,imageWidth,imageHeight,PetKind.COPIER.id);for(var slot:menu.slots)EnergyStationScreen.slot(g,leftPos+slot.x,topPos+slot.y);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y){g.drawCenteredString(font,PetText.ui("ui.pet.sema_cogalt"),108,9,0xFFFFFF);g.drawCenteredString(font,PetText.ui("ui.pet.asil_sema_korunur_1_bos_sema_harcanir"),108,23,0x7FE9DF);g.drawCenteredString(font,PetText.ui("ui.pet.dolu"),43,34,0xFFFFFF);g.drawCenteredString(font,PetText.ui("ui.pet.bos_d8e1ce80"),107,34,0xFFFFFF);g.drawCenteredString(font,PetText.ui("ui.pet.kopya"),171,34,0xFFFFFF);g.drawString(font,"+",75,48,0xFFFFFF);g.drawString(font,"→",137,48,0xFFFFFF);g.drawString(font,playerInventoryTitle,27,101,0xDDDDDD,false);}
    @Override public void render(GuiGraphics g,int x,int y,float delta){renderBackground(g, x, y, delta);copy.active=menu.ready();super.render(g,x,y,delta);renderTooltip(g,x,y);}
}
