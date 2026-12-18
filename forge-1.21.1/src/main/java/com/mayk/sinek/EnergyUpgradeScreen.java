package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class EnergyUpgradeScreen extends AbstractContainerScreen<EnergyUpgradeMenu> {
    private Button upgrade;
    public EnergyUpgradeScreen(EnergyUpgradeMenu menu,Inventory inventory,Component title) {super(menu,inventory,title);imageWidth=256;imageHeight=236;inventoryLabelY=143;inventoryLabelX=48;}
    @Override protected void init() {super.init();upgrade=addRenderableWidget(Button.builder(PetText.message("ui.pet.gelistirmeyi_ac"),b->minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0)).bounds(leftPos+58,topPos+116,140,20).build());}
    @Override protected void renderBg(GuiGraphics g,float delta,int x,int y) {EnergyStationScreen.panel(g,leftPos,topPos,imageWidth,imageHeight);for(var slot:menu.slots) EnergyStationScreen.slot(g,leftPos+slot.x,topPos+slot.y);}
    @Override protected void renderLabels(GuiGraphics g,int x,int y) {
        g.drawCenteredString(font,PetText.ui("ui.pet.enerji_gelistirmeleri_3", menu.upgrade()),128,10,0xFFFFFF);
        g.drawCenteredString(font,(menu.mastery()<3 ? PetText.ui("ui.pet.once_ustalik_3_gerekli") : PetText.ui("ui.pet.ustalik_3_kalici_gelistirmeler")),128,27,0xFFE0A1);
        if(menu.upgrade()<3) {
            int stage=4+menu.upgrade();
            g.drawCenteredString(font,PetText.ui("ui.pet.energy_next_tier",EnergyPetScreen.number(EnergyPetState.PRODUCTION[stage])),128,43,0xFFFFFF);
            var required=EnergyPetState.requirements(menu.upgrade());
            for(int i=0;i<3;i++) {g.renderItem(required[i],74+i*46,64);g.drawCenteredString(font,"×"+required[i].getCount(),82+i*46,81,0xFFE0A1);}
        } else {
            int finalStage=EnergyPetState.PRODUCTION.length-1;
            g.drawCenteredString(font,PetText.ui("ui.pet.energy_final_tier",
                EnergyPetScreen.number(EnergyPetState.PRODUCTION[finalStage]),
                EnergyPetScreen.number(EnergyPetState.CAPACITY[finalStage])),128,52,0xFFE0A1);
        }
        g.drawString(font,playerInventoryTitle,48,143,0xDDDDDD,false);
    }
    @Override public void render(GuiGraphics g,int x,int y,float delta) {renderBackground(g, x, y, delta);upgrade.active=menu.ready();super.render(g,x,y,delta);renderTooltip(g,x,y);}
}
