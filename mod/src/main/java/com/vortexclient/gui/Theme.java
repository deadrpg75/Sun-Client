package com.vortexclient.gui;

import com.vortexclient.config.ClientSettings;

/**
 * Colours for every Vortex screen and the restyled vanilla ones. "Mist" is the owner's "main menu"
 * reference (misty blue-grey, cream cards, slate ink, terracotta accent); the others are variations.
 * Fields are reassigned by {@link #apply(String)}, so read them at draw time.
 */
public final class Theme {
    public static int BG_TOP, BG_BOTTOM;
    public static int SURFACE, SURFACE_HI, SURFACE_LO, LINE;
    public static int INK, INK_STRONG, INK_SOFT, INK_FAINT;
    public static int ACCENT, OK, DANGER;
    /** Light themes draw vanilla menus light too, which needs their white text recoloured. */
    public static boolean LIGHT;
    /** True while a vanilla menu is drawn on a light theme (see MixinFontRenderer). */
    public static boolean remapActive;
    public static String name = "";

    private Theme() {}

    static { apply("Mist"); }

    public static void apply(String theme) {
        name = theme;
        DANGER = 0xFFD0574B;
        if ("Dune".equals(theme)) {
            set(0xFFF1E9DC, 0xFFDCCDB4, 0xFFF6F0E6, 0xFFFBF8F2, 0xFFEADFCC, 0xFFD3C3A8,
                    0xFF4A3A2A, 0xFF33261A, 0xFF85725D, 0xFFB3A28A, 0xFFB5532F, 0xFF6E8F4E, true);
        } else if ("Midnight".equals(theme)) {
            set(0xFF1E2A36, 0xFF111820, 0xFF25323F, 0xFF2E3D4C, 0xFF1C2731, 0xFF3A4B5C,
                    0xFFE8EDF1, 0xFFFFFFFF, 0xFF9AA8B5, 0xFF6A7886, 0xFFE08A5F, 0xFF7FB069, false);
        } else if ("Ember".equals(theme)) {
            set(0xFF2A1F1C, 0xFF161110, 0xFF33261F, 0xFF3D2E26, 0xFF271D18, 0xFF4E3B30,
                    0xFFF3E7DD, 0xFFFFFFFF, 0xFFB39C8A, 0xFF7D6858, 0xFFF08A4B, 0xFF9BC27A, false);
        } else {
            name = "Mist";
            set(0xFFE3E8EC, 0xFFC9D2DA, 0xFFEEEBE3, 0xFFF7F5F0, 0xFFE2DED3, 0xFFC9C4B8,
                    0xFF2F4253, 0xFF1E2C38, 0xFF6B7885, 0xFF9AA4AD, 0xFFC8714B, 0xFF6E9A5A, true);
        }
    }

    public static void applySaved() { apply(ClientSettings.get().theme); }

    private static void set(int bgTop, int bgBottom, int surface, int hi, int lo, int line,
                            int ink, int strong, int soft, int faint, int accent, int ok, boolean light) {
        BG_TOP = bgTop; BG_BOTTOM = bgBottom; SURFACE = surface; SURFACE_HI = hi; SURFACE_LO = lo; LINE = line;
        INK = ink; INK_STRONG = strong; INK_SOFT = soft; INK_FAINT = faint; ACCENT = accent; OK = ok; LIGHT = light;
    }

    /** {@code color} with its alpha replaced by {@code alpha} (0..255). */
    public static int alpha(int color, int alpha) { return (alpha << 24) | (color & 0xFFFFFF); }

    // ------------------------------------------------------------------ backgrounds

    /** Full backdrop for Vortex screens and vanilla menus with no world: gradient plus faint contour arcs. */
    public static void backdrop(int w, int h) {
        RenderUtil.gradient(0, 0, w, h, BG_TOP, BG_BOTTOM);
        int arc = LIGHT ? 0x33FFFFFF : 0x14FFFFFF;
        float cx = w * 0.82f, cy = h * 0.1f;
        for (int i = 0; i < 3; i++) RenderUtil.arc(cx, cy, 44 + i * 28, 0.8f, 150 + i * 12, 70, arc);
        RenderUtil.arc(w * 0.08f, h * 0.96f, 76, 0.8f, 10, 60, arc);
    }

    /** Tint over the world for menus opened in game. */
    public static void worldBackground(int w, int h) {
        if (LIGHT) RenderUtil.gradient(0, 0, w, h, alpha(BG_TOP, 0xC8), alpha(BG_BOTTOM, 0xE0));
        else RenderUtil.gradient(0, 0, w, h, alpha(BG_TOP, 0x90), alpha(BG_BOTTOM, 0xC0));
    }

    // ------------------------------------------------------------------ pieces

    /** Card with a soft shadow. */
    public static void card(float x, float y, float w, float h, float r, int color) {
        RenderUtil.roundedRect(x, y + 1, w, h, r, LIGHT ? 0x1F000000 : 0x40000000);
        RenderUtil.roundedRect(x, y, w, h, r, color);
    }

    /** Pill switch, 18 x 10. */
    public static void toggle(float x, float y, boolean on, float anim) {
        RenderUtil.roundedRect(x, y, 18, 10, 5, RenderUtil.lerpColor(LINE, ACCENT, anim));
        RenderUtil.circle(x + 5 + anim * 8, y + 5, 3.6f, 0xFFFFFFFF);
    }

    /**
     * A vanilla button in the theme. {@code slider} is the knob position 0..1 for sliders, or -1.
     * Returns the text colour to use.
     */
    public static int button(float x, float y, float w, float h, boolean hover, boolean enabled, float slider) {
        if (!enabled) {
            RenderUtil.roundedRect(x, y, w, h, 3, alpha(SURFACE, 0x80));
            return INK_FAINT;
        }
        RenderUtil.roundedRect(x, y + 1, w, h, 3, LIGHT ? 0x33000000 : 0x55000000);
        RenderUtil.roundedRect(x, y, w, h, 3, hover ? SURFACE_HI : SURFACE);
        if (slider >= 0) {
            // thin track along the bottom edge, so the label in the middle stays readable
            float tx = x + 6, tw = w - 12, ty = y + h - 4;
            float kx = tx + Math.max(0f, Math.min(1f, slider)) * tw;
            RenderUtil.roundedRect(tx, ty, tw, 1.5f, 0.75f, LINE);
            RenderUtil.roundedRect(tx, ty, kx - tx, 1.5f, 0.75f, ACCENT);
            RenderUtil.circle(kx, ty + 0.75f, 2.2f, hover ? ACCENT : INK);
        } else if (hover) {
            RenderUtil.rect(x + w / 2f - Math.min(24, w / 3f), y + h - 3, Math.min(48, w * 2 / 3f), 1, ACCENT);
        }
        return hover ? ACCENT : INK;
    }

    /**
     * Light themes only: vanilla menus draw white and grey text meant for a dark background. Near-grey
     * colours are mapped to the theme's ink; coloured text (red warnings, yellow, etc.) is left alone.
     */
    public static int remapText(int color) {
        int a = color & 0xFF000000;
        if (a == 0) a = 0xFF000000;
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        if (max - min > 40 || max < 100) return color;          // coloured, or already dark
        int ink = max >= 200 ? INK : INK_SOFT;
        return (a & 0xFF000000) | (ink & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ the old title-screen pixel-font helpers

    /** Text with extra letter spacing (Minecraft font). */
    public static void tracked(String s, float x, float y, float scale, float tracking, int color) {
        net.minecraft.client.gui.FontRenderer f = net.minecraft.client.Minecraft.getMinecraft().fontRendererObj;
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.translate(x, y, 0);
        net.minecraft.client.renderer.GlStateManager.scale(scale, scale, 1f);
        float cx = 0;
        boolean bold = s.startsWith("§l");
        String body = bold ? s.substring(2) : s;
        for (int i = 0; i < body.length(); i++) {
            String ch = (bold ? "§l" : "") + body.charAt(i);
            f.drawString(ch, cx, 0, color, false);
            cx += f.getStringWidth(ch) + tracking;
        }
        net.minecraft.client.renderer.GlStateManager.popMatrix();
    }
}
