package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.gui.screens.Screen;

/** Minigames, a tab of the Right Shift menu: the games with their best scores. Solar Sprint is the first. */
public class MinigamesScreen extends VortexScreen {
    public MinigamesScreen(Screen parent) { super(parent); }

    @Override protected String menuTab() { return "Minigames"; }

    @Override
    protected void render(float pt) {
        float top = menuBar();
        float x = 14, w = width - 28;
        Text.draw("Minigames", x, top, 12, Text.BOLD, Theme.INK_STRONG);
        Text.draw("Pick a game. Your best scores are kept here.", x, top + Text.height(12) + 2, 7, Text.REGULAR, Theme.INK_SOFT);
        float cy = top + 40, ch = 118, cw = Math.min(260, w);
        RenderUtil.roundedRect(x, cy, cw, ch, 10, 0x90101418);
        RenderUtil.roundedOutline(x, cy, cw, ch, 10, 1, 0x40FFFFFF);
        Text.draw("Solar Sprint", x + 14, cy + 14, 11, Text.BOLD, Theme.INK_STRONG);
        Text.draw("Three lanes. Jump fences, slide under beams,", x + 14, cy + 34, 7, Text.REGULAR, Theme.INK);
        Text.draw("dodge the TNT, grab the sun coins.", x + 14, cy + 46, 7, Text.REGULAR, Theme.INK);
        Text.draw("Best  " + ClientSettings.get().bestSprint, x + 14, cy + 64, 8, Text.SEMIBOLD, Theme.INK);
        button("play-sprint", "PLAY", x + 14, cy + ch - 30, 96, 18, true, () -> mc.gui.setScreen(new SolarSprint(this)));
    }
}
