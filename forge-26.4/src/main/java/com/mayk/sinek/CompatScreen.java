package com.mayk.sinek;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Keeps the 1.21.1 render(GuiGraphics, mouseX, mouseY, delta) shape on Minecraft 26.x screens.
 * 26.x extracts the menu background before extractRenderState, so renderBackground is a no-op here.
 */
public abstract class CompatScreen extends Screen {
    protected CompatScreen(Component title) { super(title); }

    @Override public final void extractRenderState(GuiGraphicsExtractor graphics) {
        render(new GuiGraphics(graphics), graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
    }

    /** Draws the screen's widgets; subclasses draw their panels first and then call super.render. */
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) { super.extractRenderState(graphics.raw()); }

    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {}
}
