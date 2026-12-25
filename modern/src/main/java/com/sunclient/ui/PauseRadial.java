package com.sunclient.ui;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.PauseScreen;

/** Minecraft's pause menu, drawn by {@link Radial}: every button (other mods' included) keeps its own action. */
public class PauseRadial extends PauseScreen {
    public PauseRadial() { super(true); }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        Radial.draw(this, g, mouseX, mouseY);
    }
}
