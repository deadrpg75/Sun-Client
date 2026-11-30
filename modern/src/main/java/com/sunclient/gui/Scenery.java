package com.sunclient.gui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Cherry Grove scenes (rendered from the 1.8.9 lobby valley): two for Sunrise, two for Sunset, drawn to cover
 * the screen with a slow drift. One textured quad per frame.
 */
public final class Scenery {
    private Scenery() {}

    private static final int TW = 1920, TH = 1080;
    public static final String[] SUNRISE = {"sunrise_1", "sunrise_2"}, SUNSET = {"sunset_1", "sunset_2"};
    public static int index;

    public static String current() {
        String[] set = Theme.light ? SUNRISE : SUNSET;
        String pick = ClientSettings.get().scene;
        for (String s : set) if (s.equals(pick)) return s;
        return set[Math.floorMod(index, set.length)];
    }

    public static void next() {
        String[] set = Theme.light ? SUNRISE : SUNSET;
        int i = 0;
        for (int k = 0; k < set.length; k++) if (set[k].equals(current())) i = k;
        ClientSettings.get().scene = set[(i + 1) % set.length];
        com.sunclient.config.Config.dirty();
    }

    /** Draws the scene covering w x h; drift 0..1 adds the slow pan. */
    public static void draw(GuiGraphics g, int w, int h, float drift) {
        Identifier id = Identifier.fromNamespaceAndPath("sunclient", "textures/gui/" + current() + ".png");
        // cover: crop the texture to the screen's aspect, zoomed 8% so it can pan
        double t = (System.currentTimeMillis() % 120000L) / 120000.0 * Math.PI * 2;
        float zoom = 1.08f;
        float sa = w / (float) h, ta = TW / (float) TH;
        float rw, rh;
        if (sa > ta) { rw = TW / zoom; rh = rw / sa; } else { rh = TH / zoom; rw = rh * sa; }
        float u = (TW - rw) / 2f + (float) Math.sin(t) * (TW - rw) / 2f * 0.8f * drift;
        float v = (TH - rh) / 2f + (float) Math.cos(t * 0.7) * (TH - rh) / 2f * 0.6f * drift;
        g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, u, v, w, h, Math.round(rw), Math.round(rh), TW, TH);
    }
}
