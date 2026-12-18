package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class FoodBasketScreen extends AbstractContainerScreen<FoodBasketMenu> {
    private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath("minecraft","textures/gui/container/generic_54.png");
    public FoodBasketScreen(FoodBasketMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);imageHeight=186;inventoryLabelY=92;
    }
    @Override public void render(GuiGraphics graphics,int mouseX,int mouseY,float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);super.render(graphics,mouseX,mouseY,delta);renderTooltip(graphics,mouseX,mouseY);
    }
    @Override protected void renderBg(GuiGraphics graphics,float delta,int mouseX,int mouseY) {
        graphics.blit(TEXTURE,leftPos,topPos,0,0,imageWidth,89);
        graphics.blit(TEXTURE,leftPos,topPos+89,0,126,imageWidth,96);
    }
    @Override protected void renderLabels(GuiGraphics graphics,int mouseX,int mouseY) {
        String linked=PetText.ui("ui.pet.bagli", menu.linkedPets());int countX=imageWidth-8-font.width(linked);
        graphics.drawString(font,font.plainSubstrByWidth(title.getString(),Math.max(0,countX-titleLabelX-6)),titleLabelX,titleLabelY,0x404040,false);
        graphics.drawString(font,linked,countX,titleLabelY,0x35633E,false);
        graphics.drawString(font,playerInventoryTitle,inventoryLabelX,inventoryLabelY,0x404040,false);
    }
}
