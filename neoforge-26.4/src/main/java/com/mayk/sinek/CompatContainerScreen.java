package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * 1.21.1-style container screen hooks (renderBg/renderLabels/render) on top of the Minecraft 26.x
 * extraction API. Background panel → widgets → labels → slots keeps the old drawing order.
 */
public abstract class CompatContainerScreen<T extends AbstractContainerMenu> extends AbstractContainerScreen<T> {
    protected CompatContainerScreen(T menu, Inventory inventory, Component title, int imageWidth, int imageHeight) {
        super(menu, inventory, title, imageWidth, imageHeight);
    }

    protected abstract void renderBg(GuiGraphics graphics, float delta, int mouseX, int mouseY);

    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) { super.extractLabels(graphics.raw()); }

    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) { super.extractRenderState(graphics.raw()); }

    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}

    /** Slot tooltips are drawn by the 26.x slot widgets themselves. */
    protected void renderTooltip(GuiGraphics graphics, int mouseX, int mouseY) {}

    @Override public void extractBackground(GuiGraphicsExtractor graphics) {
        super.extractBackground(graphics);
        renderBg(new GuiGraphics(graphics), graphics.partialTicks(), graphics.mouseX(), graphics.mouseY());
    }

    @Override protected final void extractLabels(GuiGraphicsExtractor graphics) {
        renderLabels(new GuiGraphics(graphics), graphics.mouseX(), graphics.mouseY());
    }

    @Override public final void extractRenderState(GuiGraphicsExtractor graphics) {
        render(new GuiGraphics(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }
}
