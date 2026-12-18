package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class EnergyStationScreen extends AbstractContainerScreen<EnergyStationMenu> {
    public EnergyStationScreen(EnergyStationMenu menu,Inventory inventory,Component title) {super(menu,inventory,title);imageWidth=EnergyStationLayout.WIDTH;imageHeight=EnergyStationLayout.HEIGHT;inventoryLabelX=48;inventoryLabelY=EnergyStationLayout.INVENTORY_LABEL_Y;}
    @Override protected void init() {super.init();addRenderableWidget(Button.builder(PetText.message("ui.pet.baglantiyi_kaldir"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0)).bounds(leftPos+EnergyStationLayout.UNBIND_X,topPos+EnergyStationLayout.UNBIND_Y,EnergyStationLayout.UNBIND_WIDTH,EnergyStationLayout.UNBIND_HEIGHT).build());}
    static void panel(GuiGraphics g,int x,int y,int w,int h) {g.fill(x,y,x+w,y+h,0xFF282A30);g.fill(x+2,y+2,x+w-2,y+h-2,0xFF41454D);g.hLine(x+3,x+w-4,y+2,0xFFD08747);}
    static void slot(GuiGraphics g,int x,int y) {g.fill(x-1,y-1,x+17,y+17,0xFF30343B);g.fill(x,y,x+16,y+16,0xFF7B8189);g.hLine(x,x+15,y,0xFF555B63);g.vLine(x,y,y+15,0xFF555B63);g.hLine(x,x+16,y+16,0xFFC1C5CB);g.vLine(x+16,y,y+16,0xFFC1C5CB);}
    @Override protected void renderBg(GuiGraphics g,float delta,int mouseX,int mouseY) {panel(g,leftPos,topPos,imageWidth,imageHeight);for(var slot:menu.slots) slot(g,leftPos+slot.x,topPos+slot.y);int fill=(int)(220L*menu.value(0)/Math.max(1,menu.value(1)));g.fill(leftPos+18,topPos+65,leftPos+238,topPos+74,0xFF202124);g.fill(leftPos+18,topPos+65,leftPos+18+fill,topPos+74,0xFFFFC34C);}
    @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY) {
        g.drawCenteredString(font,font.plainSubstrByWidth(title.getString(),236),128,8,0xFFFFFF);
        g.drawString(font,EnergyPetScreen.number(menu.value(0))+" / "+EnergyPetScreen.number(menu.value(1))+" FE",18,23,0xFFE0A1,false);
        g.drawString(font,PetText.ui("ui.pet.uretim_cikis_fe_t", EnergyPetScreen.number(menu.value(4)), EnergyPetScreen.number(menu.value(5))),18,36,0xFFFFFF,false);
        String status=switch(menu.value(6)) {case 1->PetText.ui("ui.pet.duraklatildi");case 2->PetText.ui("ui.pet.pet_yemek_ariyor");case 3->PetText.ui("ui.pet.pet_istasyona_geliyor");case 4->PetText.ui("ui.pet.enerji_deposu_dolu");case 5->PetText.ui("ui.pet.yakit_bos_kap_cikisini_kontrol_et");case 6->PetText.ui("ui.pet.enerji_uretiyor");default->(menu.value(8)==0 ? PetText.ui("ui.pet.p_menusunden_pet_ata") : PetText.ui("ui.pet.bagli_pet_bekleniyor"));};
        g.drawString(font,status,18,50,0xFFCFB2,false);
        g.fill(EnergyStationLayout.TIMER_X-2,EnergyStationLayout.TIMER_BOX_Y,EnergyStationLayout.TIMER_X+EnergyStationLayout.TIMER_WIDTH,EnergyStationLayout.TIMER_BOX_Y+EnergyStationLayout.TIMER_BOX_HEIGHT,0xFF30343B);
        g.drawString(font,PetText.ui("ui.pet.kalan_yakit_sn_6fa037d3", menu.value(2)/20),EnergyStationLayout.TIMER_X,EnergyStationLayout.TIMER_Y,0xFFE0A1,false);
        g.drawString(font,PetText.ui("ui.pet.yakit_hazneleri"),36,EnergyStationLayout.FUEL_LABEL_Y,0xFFFFFF,false);g.drawString(font,PetText.ui("ui.pet.aktif"),146,EnergyStationLayout.FUEL_LABEL_Y,0xFFFFFF,false);g.drawString(font,PetText.ui("ui.pet.bos_kap"),196,EnergyStationLayout.FUEL_LABEL_Y,0xFFFFFF,false);
        g.drawString(font,playerInventoryTitle,48,EnergyStationLayout.INVENTORY_LABEL_Y,0xDDDDDD,false);
    }
    @Override public void render(GuiGraphics g,int x,int y,float delta) {renderBackground(g, x, y, delta);super.render(g,x,y,delta);renderTooltip(g,x,y);}
}
