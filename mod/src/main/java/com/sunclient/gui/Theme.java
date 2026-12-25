package com.sunclient.gui;

import com.sunclient.config.ClientSettings;

/**
 * Colours for every Sun Client screen and the restyled vanilla ones, in the "Horizon" look: Sunrise (light,
 * energetic: dawn blue to warm gold) and Sunset (calm: dusk navy to coral). "Auto" follows macOS light / dark.
 * Fields are reassigned by {@link #apply(String)}, so read them at draw time.
 */
public final class Theme {
    public static int BG_TOP, BG_BOTTOM;
    public static int SURFACE, SURFACE_HI, SURFACE_LO, LINE;
    public static int INK, INK_STRONG, INK_SOFT, INK_FAINT;
    public static int ACCENT, OK, DANGER;
    /** Horizon art: sky stops, the sun's two colours and the glowing line. */
    public static int SKY_MID, SKY_LOW, SUN_A, SUN_B, HORIZON;
    /** Light themes draw vanilla menus light too, which needs their white text recoloured. */
    public static boolean LIGHT;
    /** True while a vanilla menu is drawn on a light theme (see MixinFontRenderer). */
    public static boolean remapActive;
    /** True while a vanilla menu is drawn or handles input with "HD menu text" on (see MixinFontRenderer). */
    public static boolean hdMenus;
    /** True while HUD elements draw with the Solar Font mod's HUD option on. */
    public static boolean hdHud;
    /** The resolved theme: "Sunrise" or "Sunset". */
    public static String name = "";

    private Theme() {}

    static { apply("Auto"); }

    private static volatile Boolean macDark;
    private static volatile boolean autoChanged;
    private static Thread watcher;

    /** macOS Dark mode ("Auto" uses it). Re-read every 3 s in the background, so Auto follows the Mac live. */
    private static boolean macDark() {
        if (macDark == null) macDark = readMacDark();
        if (watcher == null) {
            watcher = new Thread(new Runnable() {
                public void run() {
                    while (true) {
                        try { Thread.sleep(3000); } catch (InterruptedException e) { return; }
                        boolean now = readMacDark();
                        if (macDark != null && now != macDark) { macDark = now; autoChanged = true; }
                    }
                }
            }, "sun-theme-watch");
            watcher.setDaemon(true);
            watcher.start();
        }
        return macDark;
    }

    private static boolean readMacDark() {
        // macOS appearance / Windows app mode; other systems keep Sunset
        if (!com.sunclient.util.OS.isMac() && !com.sunclient.util.OS.isWindows()) return true;
        return com.sunclient.util.OS.systemDark();
    }

    /** Client tick: re-applies Auto when macOS switched between light and dark. */
    public static void pollAuto() {
        if (!autoChanged) return;
        autoChanged = false;
        String t = ClientSettings.get().theme;
        if (!"Sunrise".equals(t) && !"Sunset".equals(t) && !"Mist".equals(t) && !"Dune".equals(t)
                && !"Midnight".equals(t) && !"Ember".equals(t)) apply(t);
    }

    public static void apply(String theme) {
        if ("Mist".equals(theme) || "Dune".equals(theme)) theme = "Sunrise";
        if ("Midnight".equals(theme) || "Ember".equals(theme)) theme = "Sunset";
        if (!"Sunrise".equals(theme) && !"Sunset".equals(theme)) theme = macDark() ? "Sunset" : "Sunrise";
        name = theme;
        if ("Sunrise".equals(theme)) {
            set(0xFFE9F2FF, 0xFFFFE2C8, 0xFFFBF7F2, 0xFFFFFFFF, 0xFFF1EAE2, 0xFFE3D9CE,
                    0xFF18212E, 0xFF0E1520, 0xFF66758A, 0xFF9AA4B2, 0xFFF08A24, 0xFF4E9A5A, true);
            SKY_MID = 0xFFF7EFE9; SKY_LOW = 0xFFFFE9D6; SUN_A = 0xFFFFCF6B; SUN_B = 0xFFFF9A4D; HORIZON = 0xB4F08A24;
            DANGER = 0xFFE5484D;
        } else {
            set(0xFF0C1630, 0xFFE07558, 0xFF16203F, 0xFF1F2A52, 0xFF111934, 0xFF2C3762,
                    0xFFF1ECF6, 0xFFFFFFFF, 0xFF9AA0C2, 0xFF6C7198, 0xFFFF9E6B, 0xFF7CE3A6, false);
            SKY_MID = 0xFF1F2550; SKY_LOW = 0xFF6B3A63; SUN_A = 0xFFFFC58A; SUN_B = 0xFFFF7A5A; HORIZON = 0xBEFFAA82;
            DANGER = 0xFFFF7A7A;
        }
        try { applyStyle(theme); } catch (Throwable ignored) {}
    }

    /** Sub-themes: a style for each of Sunrise and Sunset (accent, sun and sky colours). */
    public static final String[] SUNRISE_STYLES = {"Classic", "Blossom", "Meadow", "Lagoon"};
    public static final String[] SUNSET_STYLES = {"Classic", "Ember", "Aurora", "Midnight"};

    /** {accent, sunA, sunB, skyMid, skyLow, bgTop, bgBottom} per style; 0 = keep. */
    private static int[] style(String theme, String st) {
        if ("Sunrise".equals(theme)) {
            if ("Blossom".equals(st)) return new int[]{0xFFE8608F, 0xFFFFC2D6, 0xFFF07AA0, 0xFFFBEAF0, 0xFFFFDCE8, 0xFFF5E8FF, 0xFFFFD6E4};
            if ("Meadow".equals(st)) return new int[]{0xFF3FA05A, 0xFFE8F59A, 0xFF9AD06A, 0xFFEFF6E4, 0xFFE2F0CC, 0xFFE4F4FF, 0xFFD8EEC4};
            if ("Lagoon".equals(st)) return new int[]{0xFF1E9FB8, 0xFFB8F0F0, 0xFF4CC8D8, 0xFFE6F6F8, 0xFFCDEFF2, 0xFFDDF0FF, 0xFFC6ECF0};
        } else {
            if ("Ember".equals(st)) return new int[]{0xFFFF5A3C, 0xFFFFB070, 0xFFE8402A, 0xFF3A1A2A, 0xFF7A2A2A, 0xFF140A18, 0xFFC8402A};
            if ("Aurora".equals(st)) return new int[]{0xFF5CE0B0, 0xFFA8FFD8, 0xFF7A6BFF, 0xFF16304A, 0xFF2A5A6A, 0xFF08142A, 0xFF3AA08A};
            if ("Midnight".equals(st)) return new int[]{0xFF8AA8FF, 0xFFE8ECFF, 0xFF9AA8D8, 0xFF141C3A, 0xFF22305A, 0xFF060A18, 0xFF2A3A6A};
        }
        return null;
    }

    private static void applyStyle(String theme) {
        com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
        int[] v = style(theme, "Sunrise".equals(theme) ? s.sunriseStyle : s.sunsetStyle);
        if (v == null) return;
        ACCENT = v[0]; SUN_A = v[1]; SUN_B = v[2]; SKY_MID = v[3]; SKY_LOW = v[4]; BG_TOP = v[5]; BG_BOTTOM = v[6];
        HORIZON = alpha(v[2], 0xB4);
    }

    /** The accent / sun colours of a style, for previews: {accent, sunA, sunB, bgTop, bgBottom}. */
    public static int[] preview(String theme, String st) {
        int[] v = style(theme, st);
        if (v != null) return new int[]{v[0], v[1], v[2], v[5], v[6]};
        return "Sunrise".equals(theme) ? new int[]{0xFFF08A24, 0xFFFFCF6B, 0xFFFF9A4D, 0xFFE9F2FF, 0xFFFFE2C8}
                : new int[]{0xFFFF9E6B, 0xFFFFC58A, 0xFFFF7A5A, 0xFF0C1630, 0xFFE07558};
    }

    private static int[] saved;
    private static boolean savedLight;

    /** Daybreak: warm off-white paper, espresso ink, orange kicker. Used by the lobby's non-play tabs; undo with endDaybreak. */
    public static void daybreak() {
        if (saved != null) return;
        saved = new int[]{BG_TOP, BG_BOTTOM, SURFACE, SURFACE_HI, SURFACE_LO, LINE, INK, INK_STRONG, INK_SOFT, INK_FAINT, ACCENT, OK, DANGER};
        savedLight = LIGHT;
        set(0xFFFFF7EE, 0xFFFFF7EE, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFF6EDE3, 0xFFEADCCD,
                0xFF24170F, 0xFF24170F, 0xFF8A7262, 0xFFB09C8C, 0xFFE8743B, 0xFF4E9A5A, true);
        DANGER = 0xFFD9483B;
    }

    public static void endDaybreak() {
        if (saved == null) return;
        int[] v = saved;
        set(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], savedLight);
        DANGER = v[12];
        saved = null;
    }

    public static boolean isDaybreak() { return saved != null; }

    public static void applySaved() { apply(ClientSettings.get().theme); }

    private static void set(int bgTop, int bgBottom, int surface, int hi, int lo, int line,
                            int ink, int strong, int soft, int faint, int accent, int ok, boolean light) {
        BG_TOP = bgTop; BG_BOTTOM = bgBottom; SURFACE = surface; SURFACE_HI = hi; SURFACE_LO = lo; LINE = line;
        INK = ink; INK_STRONG = strong; INK_SOFT = soft; INK_FAINT = faint; ACCENT = accent; OK = ok; LIGHT = light;
    }

    /** {@code color} with its alpha replaced by {@code alpha} (0..255). */
    public static int alpha(int color, int alpha) { return (alpha << 24) | (color & 0xFFFFFF); }

    // ------------------------------------------------------------------ backgrounds

    /** Full backdrop for Sun Client screens and vanilla menus with no world: the Horizon sky and its glowing line. */
    public static void backdrop(int w, int h) {
        horizon(w, h, false);
    }

    /**
     * The Horizon: sky gradient down to the line at 72% height, a calmer band below, the glowing line and (on the
     * title screen) the sun half risen behind it.
     */
    public static void horizon(int w, int h, boolean sun) {
        // opaque base first: loading screens (joining a server) don't clear the frame, so the see-through washes
        // below used to stack up frame after frame and the screen slowly went dark
        RenderUtil.rect(0, 0, w, h, 0xFF000000 | (BG_TOP & 0xFFFFFF));
        // the Cherry Grove scene of the theme, under a wash of the theme's colours so text stays readable
        try {
            Scenery.draw(0, 0, w, h, 0.55f);
            RenderUtil.gradient(0, 0, w, h, alpha(BG_TOP, LIGHT ? 0xC8 : 0xB4), alpha(LIGHT ? SURFACE_LO : BG_TOP, LIGHT ? 0xE0 : 0xD8));
            RenderUtil.beam(0, h * 0.72f, w, alpha(HORIZON, 0x50));
            return;
        } catch (Throwable ignored) {}
        float hy = h * 0.72f;
        RenderUtil.gradient(0, 0, w, hy * 0.55f, BG_TOP, SKY_MID);
        RenderUtil.gradient(0, hy * 0.55f, w, hy * 0.45f + 0.5f, SKY_MID, LIGHT ? SKY_LOW : BG_BOTTOM);
        RenderUtil.gradient(0, hy, w, h - hy, LIGHT ? SKY_LOW : RenderUtil.lerpColor(BG_BOTTOM, BG_TOP, 0.55f), LIGHT ? SURFACE_LO : BG_TOP);
        if (sun) {
            float r = Math.min(w, h) * 0.16f, cx = w * 0.8f;
            RenderUtil.halfDisc(cx, hy, r * 2.2f, alpha(SUN_B, 0x18));      // glow stays above the horizon
            RenderUtil.halfDisc(cx, hy, r * 1.5f, alpha(SUN_A, 0x22));
            RenderUtil.halfDisc(cx, hy, r, SUN_B);
            RenderUtil.halfDisc(cx, hy - r * 0.05f, r * 0.92f, RenderUtil.lerpColor(SUN_B, SUN_A, 0.6f));
            for (int i = 1; i <= 3; i++) {
                float lw = r * 2 * (1 - i * 0.22f);
                RenderUtil.roundedRect(cx - lw / 2f, hy + i * 3.2f, lw, 0.9f, 0.45f, alpha(SUN_B, 0x70 - i * 0x18));
            }
        }
        RenderUtil.beam(0, hy, w, HORIZON);
    }

    /** Behind Minecraft's menus: the scene, or in a world the game itself under a tint. */
    public static void menuBackdrop(int w, int h) {
        if (net.minecraft.client.Minecraft.getMinecraft().theWorld == null) backdrop(w, h);
        else worldBackground(w, h);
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
        // see-through glass in the theme's colour; without glass a translucent box
        int body = LIGHT ? 0xFFFFFFFF : 0xFF1A1526;
        if (!Glass.lazy(x, y, w, h, 5, alpha(body, !enabled ? 0x30 : LIGHT ? hover ? 0xA0 : 0x78 : hover ? 0x38 : 0x58)))
            RenderUtil.roundedRect(x, y, w, h, 5, alpha(hover ? SURFACE_HI : SURFACE, enabled ? LIGHT ? 0xC0 : 0x88 : 0x50));
        if (!enabled) return INK_FAINT;
        if (hover) RenderUtil.roundedRect(x, y, w, h, 5, alpha(ACCENT, 0x20));
        RenderUtil.roundedOutline(x, y, w, h, 5, 0.6f, alpha(hover ? ACCENT : LIGHT ? INK : 0xFFFFFF, hover ? 0xB0 : 0x28));
        if (slider >= 0) {
            // the button fills up like a gauge: an accent wash up to a glowing pill knob, the label stays on top
            float k = Math.max(0f, Math.min(1f, slider)), kx = x + 3 + k * (w - 6);
            if (kx - x - 1 > 1) RenderUtil.roundedRect(x + 1, y + 1, kx - x - 1, h - 2, 4f, alpha(ACCENT, hover ? 0x70 : 0x4C));
            for (int i = 1; i < 4; i++) RenderUtil.roundedRect(x + 1 + (w - 2) * i / 4f, y + h - 3.5f, 0.75f, 1.5f, 0.3f, alpha(INK, 0x30));
            RenderUtil.roundedRect(kx - 3.5f, y + 1.5f, 7, h - 3, 3.5f, alpha(ACCENT, hover ? 0x60 : 0x38));
            RenderUtil.roundedRect(kx - 2, y + 2.5f, 4, h - 5, 2, hover ? 0xFFFFFFFF : ACCENT);
        } else if (hover) {
            float bw = Math.min(64, w * 0.7f);
            RenderUtil.beam(x + w / 2f - bw / 2f, y + h - 2.5f, bw, ACCENT);       // Horizon beam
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
