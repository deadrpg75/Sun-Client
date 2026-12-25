package com.sunclient.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;

/** Minecraft's pause menu, drawn by {@link Radial}: every button (other mods' included) keeps its own action. */
public class PauseRadial extends PauseScreen {
    public PauseRadial() { super(true); }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        int mx = g.mouseX(), my = g.mouseY(); float pt = g.deltaTracker().getGameTimeDeltaPartialTick(true);}

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        int mouseX = g.mouseX(), mouseY = g.mouseY(); float pt = g.deltaTracker().getGameTimeDeltaPartialTick(true);
        Radial.draw(this, g, mouseX, mouseY);
    }
}
