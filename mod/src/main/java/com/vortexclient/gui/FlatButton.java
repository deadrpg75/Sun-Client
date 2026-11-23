package com.vortexclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;

/** Rounded, flat button with a hover fade. */
public class FlatButton extends GuiButton {
    private float hover;
    private final boolean primary;

    public FlatButton(int id, int x, int y, int w, int h, String text, boolean primary) {
        super(id, x, y, w, h, text);
        this.primary = primary;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY) {
        if (!visible) return;
        hovered = mouseX >= xPosition && mouseY >= yPosition && mouseX < xPosition + width && mouseY < yPosition + height;
        hover = RenderUtil.approach(hover, hovered && enabled ? 1f : 0f, 0.25f);

        int base = primary ? 0xFF6E5FF0 : 0xC0181622;
        int top = primary ? 0xFF9A8DFF : 0xE02A2640;
        RenderUtil.roundedRect(xPosition, yPosition, width, height, 5, RenderUtil.lerpColor(base, top, hover));
        if (!primary) {
            int border = RenderUtil.lerpColor(0x30FFFFFF, 0xAA8A7CFF, hover);
            RenderUtil.roundedRect(xPosition, yPosition + height - 1, width, 1, 0, border);
        }
        int color = enabled ? RenderUtil.TEXT : RenderUtil.MUTED;
        RenderUtil.textCentered(displayString, xPosition + width / 2f, yPosition + (height - 8) / 2f, color);
    }
}
