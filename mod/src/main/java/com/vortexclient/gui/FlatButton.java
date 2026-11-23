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

        int base = primary ? 0xFFC8714B : 0xC0243444;
        int top = primary ? 0xFFD98A66 : 0xE0344A5C;
        RenderUtil.roundedRect(xPosition, yPosition, width, height, 5, RenderUtil.lerpColor(base, top, hover));
        if (!primary) {
            int border = RenderUtil.lerpColor(0x30FFFFFF, 0xAAC8714B, hover);
            RenderUtil.roundedRect(xPosition, yPosition + height - 1, width, 1, 0, border);
        }
        int color = enabled ? RenderUtil.TEXT : RenderUtil.MUTED;
        RenderUtil.textCentered(displayString, xPosition + width / 2f, yPosition + (height - 8) / 2f, color);
    }
}
