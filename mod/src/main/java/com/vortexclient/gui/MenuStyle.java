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
                Theme.INK, Theme.INK_STRONG, Theme.INK_SOFT, Theme.INK_FAINT};
        savedLight = Theme.LIGHT;
        Theme.BG_TOP = 0xFF000000 | rgb();
        Theme.SURFACE = 0x14FFFFFF; Theme.SURFACE_HI = 0x2CFFFFFF; Theme.SURFACE_LO = 0x20FFFFFF; Theme.LINE = 0xFF50555E;
        Theme.INK = 0xFFE4E7EB; Theme.INK_STRONG = 0xFFFFFFFF; Theme.INK_SOFT = 0xFFB4B9C1; Theme.INK_FAINT = 0xFF868C96;
        Theme.LIGHT = false;
    }

    public static void pop() {
        if (saved == null) return;
        Theme.BG_TOP = saved[0]; Theme.SURFACE = saved[1]; Theme.SURFACE_HI = saved[2]; Theme.SURFACE_LO = saved[3];
        Theme.LINE = saved[4]; Theme.INK = saved[5]; Theme.INK_STRONG = saved[6]; Theme.INK_SOFT = saved[7]; Theme.INK_FAINT = saved[8];
        Theme.LIGHT = savedLight;
        saved = null;
    }

    /** A filled rounded box with a thin border. */
    public static void box(float x, float y, float w, float h, float r, int fill, int border) {
        RenderUtil.roundedRect(x, y, w, h, r, fill);
        RenderUtil.roundedOutline(x + 0.25f, y + 0.25f, w - 0.5f, h - 0.5f, r, 0.5f, border);
    }

    /** Pop-ups and bars over the HUD: the chosen tint, solid enough to read over anything. */
    public static void popup(float x, float y, float w, float h, float r) {
        RenderUtil.roundedRect(x, y + 1.5f, w, h, r, 0x40000000);
        box(x, y, w, h, r, Theme.alpha(rgb(), Math.max(0xEC, Math.round(opacity() * 2.55f))), 0x30FFFFFF);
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
