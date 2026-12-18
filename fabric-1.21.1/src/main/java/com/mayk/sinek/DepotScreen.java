package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public final class DepotScreen extends AbstractContainerScreen<DepotMenu> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/generic_54.png");
    private Button previous;
    private Button next;

    public DepotScreen(DepotMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 248;
        inventoryLabelY = 128;
    }

    @Override protected void init() {
        super.init();
        previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> changePage(0))
            .bounds(leftPos + 8, topPos + 224, 24, 20).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), button -> changePage(1))
            .bounds(leftPos + 144, topPos + 224, 24, 20).build());
    }

    private void changePage(int direction) {
        clearDraggingState();
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, direction);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        renderBackground(graphics, mouseX, mouseY, delta);
        previous.visible = next.visible = menu.pages() > 1;
        previous.active = menu.page() > 0;
        next.active = menu.page() + 1 < menu.pages();
        super.render(graphics, mouseX, mouseY, delta);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override protected void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, 125);
        graphics.blit(TEXTURE, leftPos, topPos + 125, 0, 126, imageWidth, 96);
        graphics.fill(leftPos, topPos+221, leftPos+imageWidth, topPos+248, 0xFF373737);
        graphics.fill(leftPos+1, topPos+221, leftPos+imageWidth-1, topPos+247, 0xFFC6C6C6);
        graphics.hLine(leftPos+2,leftPos+imageWidth-3,topPos+222,0xFFFFFFFF);
    }

    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), 160), titleLabelX, titleLabelY, 0x404040, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
        String pageText = PetText.ui("ui.pet.sayfa_sayisi", menu.page() + 1, menu.pages());
        graphics.drawString(font, pageText, (imageWidth-font.width(pageText))/2, 230, 0x404040, false);
    }
}
