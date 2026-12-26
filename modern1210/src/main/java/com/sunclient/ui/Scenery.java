package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;

/** The Cherry Grove scenes (the same renders as 1.8.9): three for Sunrise, three for Sunset. */
public final class Scenery {
    private Scenery() {}

    private static final String[] SUNRISE = {"sunrise_1", "sunrise_2", "sunrise_3"};
    private static final String[] SUNRISE_NAMES = {"Blossom morning", "Clear noon", "Misty dawn"};
    private static final String[] SUNSET = {"sunset_1", "sunset_2", "sunset_3"};
    private static final String[] SUNSET_NAMES = {"Golden hour", "Dusk", "Blue hour"};
    public static final float W = 1920, H = 1080;

    private static String[] set() { return Theme.LIGHT ? SUNRISE : SUNSET; }

    public static int count() { return set().length; }

    public static int index() { return Math.abs(ClientSettings.get().cherryView) % count(); }

    public static String name(int i) { return (Theme.LIGHT ? SUNRISE_NAMES : SUNSET_NAMES)[Math.abs(i) % count()]; }

    public static ResourceLocation photo() { return photo(index()); }

    public static ResourceLocation photo(int i) { return ResourceLocation.fromNamespaceAndPath("sunclient", "textures/gui/" + set()[Math.abs(i) % count()] + ".png"); }

    public static void next() {
        ClientSettings s = ClientSettings.get();
        s.cherryView = (index() + 1) % count();
        s.persist();
    }

    /** The current scene, cropped to fill (x, y, w, h); {@code focusY} 0..1 picks which part stays when cropping. */
    public static void draw(float x, float y, float w, float h, float focusY) {
        draw(photo(), W, H, x, y, w, h, focusY);
    }

    public static void draw(ResourceLocation tex, float pw, float ph, float x, float y, float w, float h, float focusY) {
        if (RenderUtil.G == null) return;
        float u = 0, v = 0, uw = pw, vh = ph;
        if (w / h > pw / ph) { vh = pw * h / w; v = (ph - vh) * focusY; }
        else { uw = ph * w / h; u = (pw - uw) / 2f; }
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iw = (int) Math.ceil(x + w) - ix, ih = (int) Math.ceil(y + h) - iy;
        RenderUtil.G.blit(RenderPipelines.GUI_TEXTURED, tex, ix, iy, u, v, iw, ih, Math.round(uw), Math.round(vh), (int) pw, (int) ph);
    }
}
