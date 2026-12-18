package com.mayk.sinek;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Thin adapter with the 1.20.1/1.21.1 GuiGraphics drawing calls the mod's screens use, forwarding to the
 * Minecraft 26.x GuiGraphicsExtractor. Keeping the old call shape keeps every panel's layout unchanged.
 */
public final class GuiGraphics {
    private final GuiGraphicsExtractor raw;

    public GuiGraphics(GuiGraphicsExtractor raw) { this.raw = raw; }
    public GuiGraphicsExtractor raw() { return raw; }

    /** Old Font treated a colour without alpha bits as opaque; 26.x skips text with alpha 0. */
    static int textColor(int color) { return (color & 0xFC000000) == 0 ? color | 0xFF000000 : color; }

    public int drawString(Font font, String text, int x, int y, int color) { return drawString(font, text, x, y, color, true); }
    public int drawString(Font font, String text, int x, int y, int color, boolean shadow) {
        if (text == null) return x;
        raw.text(font, text, x, y, textColor(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }
    public int drawString(Font font, Component text, int x, int y, int color) { return drawString(font, text, x, y, color, true); }
    public int drawString(Font font, Component text, int x, int y, int color, boolean shadow) {
        raw.text(font, text, x, y, textColor(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }
    public int drawString(Font font, FormattedCharSequence text, int x, int y, int color) { return drawString(font, text, x, y, color, true); }
    public int drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        raw.text(font, text, x, y, textColor(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public void drawCenteredString(Font font, String text, int x, int y, int color) { raw.centeredText(font, text, x, y, textColor(color)); }
    public void drawCenteredString(Font font, Component text, int x, int y, int color) { raw.centeredText(font, text, x, y, textColor(color)); }
    public void drawCenteredString(Font font, FormattedCharSequence text, int x, int y, int color) { raw.centeredText(font, text, x, y, textColor(color)); }

    /** 1.21.1 drawWordWrap drew without a shadow. */
    public void drawWordWrap(Font font, FormattedText text, int x, int y, int width, int color) {
        raw.textWithWordWrap(font, text, x, y, width, textColor(color), false);
    }

    public void fill(int x0, int y0, int x1, int y1, int color) { raw.fill(x0, y0, x1, y1, color); }
    public void hLine(int x0, int x1, int y, int color) { raw.horizontalLine(x0, x1, y, color); }
    public void vLine(int x, int y0, int y1, int color) { raw.verticalLine(x, y0, y1, color); }

    /** Old blit(texture, x, y, u, v, width, height) assumed a 256x256 texture. */
    public void blit(Identifier texture, int x, int y, int u, int v, int width, int height) {
        raw.blit(GuiPipeline.TEXTURED, texture, x, y, u, v, width, height, 256, 256);
    }

    public void renderItem(ItemStack stack, int x, int y) { raw.item(stack, x, y); }
    public void renderItemDecorations(Font font, ItemStack stack, int x, int y) { raw.itemDecorations(font, stack, x, y); }
    public void renderTooltip(Font font, ItemStack stack, int x, int y) { raw.setTooltipForNextFrame(font, stack, x, y); }
    public void renderTooltip(Font font, Component text, int x, int y) { raw.setTooltipForNextFrame(font, text, x, y); }
    public void renderComponentTooltip(Font font, List<Component> lines, int x, int y) { raw.setComponentTooltipForNextFrame(font, lines, x, y); }
}
