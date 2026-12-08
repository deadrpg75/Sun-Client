package com.vortexclient.gui;

import com.vortexclient.config.ClientSettings;

/**
 * The look of Solar Mods and the HUD editor: dark glass whatever the theme, with the theme's accent. The background
 * is "Translucent" (the game shows through) or "Semi-solid", each with its own opacity, in one of {@link #TINTS}.
 */
public final class MenuStyle {
    private MenuStyle() {}

    public static final String[] BACKGROUNDS = {"Translucent", "Semi-solid"};
    public static final String[] TINTS = {"Graphite", "Black", "Midnight", "Plum", "Forest"};
    private static final int[] TINT_RGB = {0x16181D, 0x070809, 0x0D1428, 0x1D1426, 0x0F1C18};

    public static final int ON = 0xFF2E9E62, ON_HI = 0xFF39B774, OFF = 0xFF8E3444, OFF_HI = 0xFFA94055;

    private static int[] saved;
    private static boolean savedLight;

    public static boolean solid() { return "Semi-solid".equals(ClientSettings.get().menuBackground); }

    public static int min() { return solid() ? 80 : 30; }

    public static int max() { return solid() ? 100 : 75; }

    public static int opacity() {
        int v = solid() ? ClientSettings.get().menuSolid : ClientSettings.get().menuTranslucent;
        return Math.max(min(), Math.min(max(), v));
    }

    public static void opacity(int v) {
        v = Math.max(min(), Math.min(max(), v));
        if (solid()) ClientSettings.get().menuSolid = v; else ClientSettings.get().menuTranslucent = v;
    }

    public static int rgb(String tint) {
        for (int i = 0; i < TINTS.length; i++) if (TINTS[i].equals(tint)) return TINT_RGB[i];
        return TINT_RGB[0];
    }

    public static int rgb() { return rgb(ClientSettings.get().menuTint); }

    /** The panel colour with the chosen opacity. */
    public static int background() { return Theme.alpha(rgb(), Math.round(opacity() * 2.55f)); }

    /** Swaps the theme's surface and text colours for the menu's; always undone with {@link #pop()}. */
    public static void push() {
        if (saved != null) return;
        saved = new int[]{Theme.BG_TOP, Theme.SURFACE, Theme.SURFACE_HI, Theme.SURFACE_LO, Theme.LINE,
                Theme.INK, Theme.INK_STRONG, Theme.INK_SOFT, Theme.INK_FAINT, Theme.ACCENT};
        savedLight = Theme.LIGHT;
        Theme.BG_TOP = 0xFF000000 | rgb();
        int base = 0xFF000000 | rgb();       // tinted, so pages that set their own opacity stay dark
        Theme.SURFACE = Theme.alpha(RenderUtil.lerpColor(base, 0xFFFFFFFF, 0.12f), 0x80);
        Theme.SURFACE_HI = Theme.alpha(RenderUtil.lerpColor(base, 0xFFFFFFFF, 0.30f), 0xA0);
        Theme.SURFACE_LO = Theme.alpha(RenderUtil.lerpColor(base, 0xFFFFFFFF, 0.18f), 0x90); Theme.LINE = 0xFF50555E;
        Theme.INK = 0xFFE4E7EB; Theme.INK_STRONG = 0xFFFFFFFF; Theme.INK_SOFT = 0xFFB4B9C1; Theme.INK_FAINT = 0xFF868C96;
        Theme.ACCENT = Look.lo();
        Theme.LIGHT = false;
    }

    /** After Theme.apply in the middle of a menu frame (the theme previews): the menu's colours again. */
    public static void refresh() {
        if (saved == null) return;
        int[] keep = saved;
        boolean light = savedLight;
        saved = null;
        push();
        saved = keep;
        savedLight = light;
    }

    public static void pop() {
        if (saved == null) return;
        Theme.BG_TOP = saved[0]; Theme.SURFACE = saved[1]; Theme.SURFACE_HI = saved[2]; Theme.SURFACE_LO = saved[3];
        Theme.LINE = saved[4]; Theme.INK = saved[5]; Theme.INK_STRONG = saved[6]; Theme.INK_SOFT = saved[7]; Theme.INK_FAINT = saved[8]; Theme.ACCENT = saved[9];
        Theme.LIGHT = savedLight;
        saved = null;
    }

    /** A filled rounded box with a thin border. */
    public static void box(float x, float y, float w, float h, float r, int fill, int border) {
        RenderUtil.roundedRect(x, y, w, h, r, fill);
        RenderUtil.roundedOutline(x + 0.25f, y + 0.25f, w - 0.5f, h - 0.5f, r, 0.5f, border);
    }

    /** A glass box: liquid glass when it's on, else a plain tinted box with a border. */
    public static void glass(float x, float y, float w, float h, float r, int tint) {
        if (!Glass.draw(x, y, w, h, r, tint)) box(x, y, w, h, r, tint, 0x38FFFFFF);
    }

    /** The Solar Mods panel. */
    static void panel(float w, float h) {
        glass(0, 0, w, h, 14, background());
    }

    /** Pop-ups and bars over the HUD: the chosen tint, solid enough to read over anything. */
    public static void popup(float x, float y, float w, float h, float r) {
        RenderUtil.roundedRect(x, y + 1.5f, w, h, r, 0x40000000);
        glass(x, y, w, h, r, Theme.alpha(rgb(), Glass.on() ? Math.max(0xB8, Math.round(opacity() * 2.55f)) : Math.max(0xEC, Math.round(opacity() * 2.55f))));
    }

    /** The Sun Client mark: a half-risen sun over the horizon, {@code r} its radius. */
    public static void mark(float cx, float cy, float r) {
        RenderUtil.ring(cx, cy, r, r * 1.5f, Theme.alpha(Theme.SUN_A, 0x38), Theme.alpha(Theme.SUN_A, 0));
        RenderUtil.halfDisc(cx, cy, r, Theme.SUN_A);
        float[] widths = {3.1f, 1.9f, 1f};
        for (int i = 0; i < 3; i++)
            RenderUtil.roundedRect(cx - r * widths[i] / 2f, cy + r * (0.14f + 0.34f * i), r * widths[i], r * 0.16f, r * 0.08f,
                    i == 0 ? 0xFFFFFFFF : Theme.alpha(Theme.SUN_B, 0xE0 - i * 0x40));
    }
}
