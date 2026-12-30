package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.gui.screens.Screen;

/** Minigames, a tab of the Right Shift menu: the games with their best scores, and the party games still to come. */
public class MinigamesScreen extends SunScreen {
    public MinigamesScreen(Screen parent) { super(parent); }

    @Override protected String menuTab() { return "Minigames"; }

    @Override
    protected void render(float pt) {
        float top = menuBar();
        float x = 14, w = width - 28;
        Text.draw("Minigames", x, top, 12, Text.BOLD, Theme.INK_STRONG);
        Text.draw("Pick a game. Your best scores are kept here.", x, top + Text.height(12) + 2, 7, Text.REGULAR, Theme.INK_SOFT);
        float cy = top + 40, ch = 122, gap = 10, cw = Math.min(250, (w - gap * 2) / 3f);
        if (cw < 150) cw = (w - gap) / 2f;
        float[] cx = new float[3], cyy = new float[3];
        int perRow = cw * 3 + gap * 2 <= w ? 3 : 2;
        for (int i = 0; i < 3; i++) { cx[i] = x + (i % perRow) * (cw + gap); cyy[i] = cy + (i / perRow) * (ch + gap); }
        ClientSettings s = ClientSettings.get();

        card(cx[0], cyy[0], cw, ch, "Solar Sprint", "Three lanes. Jump fences, slide under beams, dodge TNT, grab gold.");
        Text.draw("Best  " + s.bestSprint, cx[0] + 12, cyy[0] + ch - 50, 8, Text.SEMIBOLD, Theme.INK);
        button("play-sprint", "PLAY", cx[0] + 12, cyy[0] + ch - 30, 90, 18, true, () -> mc.gui.setScreen(new SolarSprint(this)));

        card(cx[1], cyy[1], cw, ch, "Flappy Blocks", "Glide with your elytra between block pillars. 25 on Insane wins the Phoenix Wings.");
        int[] best = s.bestFlappy == null || s.bestFlappy.length < 4 ? new int[4] : s.bestFlappy;
        float bw = (cw - 24 - 9) / 4f;
        for (int l = 0; l < 4; l++) {
            final int lv = l;
            float bx = cx[1] + 12 + l * (bw + 3);
            Text.draw("Best " + best[l], bx + 2, cyy[1] + ch - 44, 6.5f, Text.REGULAR, Theme.INK_SOFT);
            button("flappy" + l, FlappyBlocks.LEVELS[l], bx, cyy[1] + ch - 30, bw, 18, l == 1, () -> mc.gui.setScreen(new FlappyBlocks(this, lv)));
        }

        card(cx[2], cyy[2], cw, ch, "Party Games", "Ghost Glide and Prism Party. Solo for now, parties coming soon.");
        float pw = (cw - 24 - 6) / 2f;
        button("play-glide", "Ghost Glide", cx[2] + 12, cyy[2] + ch - 30, pw, 18, false, () -> mc.gui.setScreen(new GhostGlide(this)));
        button("play-prism", "Prism Party", cx[2] + 12 + pw + 6, cyy[2] + ch - 30, pw, 18, false, () -> mc.gui.setScreen(new PrismParty(this)));
        String soon = "PARTIES SOON";
        float sw = Text.width(soon, 6.5f, Text.BOLD) + 14;
        RenderUtil.roundedRect(cx[2] + cw - sw - 10, cyy[2] + 12, sw, 13, 6.5f, Theme.alpha(Theme.ACCENT, 0x40));
        Text.draw(soon, cx[2] + cw - sw - 3, cyy[2] + 12 + (13 - Text.height(6.5f)) / 2f, 6.5f, Text.BOLD, Theme.ACCENT);
    }

    private void card(float x, float y, float w, float h, String title, String desc) {
        RenderUtil.roundedRect(x, y, w, h, 10, 0x90101418);
        RenderUtil.roundedOutline(x, y, w, h, 10, 1, 0x40FFFFFF);
        Text.draw(title, x + 12, y + 12, 11, Text.BOLD, Theme.INK_STRONG);
        float ty = y + 32;
        for (String l : Text.wrap(desc, w - 24, 7, Text.REGULAR)) { Text.draw(l, x + 12, ty, 7, Text.REGULAR, Theme.INK); ty += Text.height(7) + 2; }
    }
}
