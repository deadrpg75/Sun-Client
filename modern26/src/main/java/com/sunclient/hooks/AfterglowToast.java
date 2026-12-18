package com.sunclient.hooks;

import com.sunclient.util.Afterglow;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Afterglow's status in the top right: REC timer and short messages. */
public final class AfterglowToast {
    private AfterglowToast() {}
    public static void draw(GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        String s = Afterglow.toast();
        int c = 0xFFFFD27A;
        if (s == null && Afterglow.recording()) {
            long t = Afterglow.recordingSeconds();
            s = "● REC " + t / 60 + ":" + String.format("%02d", t % 60);
            c = 0xFFFF5555;
        }
        if (s == null) return;
        int x = g.guiWidth() - mc.font.width(s) - 6, y = 6;
        g.text(mc.font, s, x, y, c, true);
    }
}
