package com.vortexclient.gui;

import com.vortexclient.config.ClientSettings;

/**
 * The look options of the Right Shift menu (Appearance → Look): colour scheme, corners, button shape, switches, card
 * style, edges and blur. The orbit, mod cards, Locker and Sunmarket draw their accents, radii, buttons and cards
 * through here, so a change shows everywhere at once.
 */
public final class Look {
    private Look() {}

    public static final String[] SCHEMES = {"Sunset", "Sunrise", "Eclipse", "Aurora", "Ember", "Tide"};
    /** Per scheme: gradient top, gradient bottom, text on the accent, small accent text. */
    private static final int[][] SCHEME = {
            {0xFFFFC48A, 0xFFFF8A5C, 0xFF2A1206, 0xFFFFB36B},
            {0xFFFFE08A, 0xFFFFAA47, 0xFF2A1A06, 0xFFFFD27A},
            {0xFFF5D27A, 0xFFC8962E, 0xFF14100A, 0xFFF5C451},
            {0xFF8AF5D2, 0xFF34B9A0, 0xFF062A22, 0xFF7DF0C8},
            {0xFFFF9A7A, 0xFFE0443A, 0xFF2A0806, 0xFFFF9A7A},
            {0xFFA8ECFF, 0xFF4A9FE8, 0xFF061A2A, 0xFF9BE7FF}};
    public static final String[] CORNERS = {"Square", "Soft", "Round", "Extra round"};
    private static final float[] CORNER = {0.2f, 0.55f, 1f, 1.45f};
    public static final String[] BUTTONS = {"Pill", "Rounded", "Square", "Notch"};
    public static final String[] TOGGLES = {"Switch", "Pill", "Dot"};
    public static final String[] CARDS = {"Raised", "Flat", "Outline"};
    public static final String[] EDGES = {"Hairline", "Glow", "None"};
    public static final String[] BLURS = {"Off", "Soft", "Strong"};
    public static final String[] SIZES = {"Compact", "Normal", "Large"};
    private static final float[] SIZE = {1.35f, 1.6f, 1.85f};
    public static final String[] HEADINGS = {"Sora", "Inter"};

    private static ClientSettings s() { return ClientSettings.get(); }

    private static int index(String[] list, String v) {
        for (int i = 0; i < list.length; i++) if (list[i].equals(v)) return i;
        return 0;
    }

    private static int[] scheme() { return SCHEME[index(SCHEMES, s().lookScheme)]; }

    public static int[] scheme(String name) { return SCHEME[index(SCHEMES, name)]; }

    /** Accent gradient top / bottom. */
    public static int hi() { return scheme()[0]; }
    public static int lo() { return scheme()[1]; }
    /** Text and icons drawn on the accent. */
    public static int ink() { return scheme()[2]; }
    /** Small accent text (kickers, labels). */
    public static int kicker() { return scheme()[3]; }
    /** Light accent for selected labels and borders. */
    public static int soft() { return RenderUtil.lerpColor(hi(), 0xFFFFFFFF, 0.35f); }

    /** A corner radius scaled by the Corners option. */
    public static float r(float base) { return base * CORNER[index(CORNERS, s().lookCorners)]; }

    public static float blur() { int i = index(BLURS, s().glassBlur); return i == 2 ? 12f : 7f; }

    /** Screen points per layout unit of the Right Shift panel (the Size option). */
    public static float panelPoints() { return SIZE[index(SIZES, s().lookSize)]; }

    public static int sizeIndex() { return index(SIZES, s().lookSize); }

    /** Headings in Inter instead of Sora (the Headings option). */
    public static boolean interHeadings() { return "Inter".equals(s().lookHeadings); }

    public static boolean blurOn() { return s().liquidGlass; }

    /** Button corner radius for a button h tall. */
    public static float buttonR(float h) {
        switch (index(BUTTONS, s().lookButtons)) {
            case 1: return h * 0.3f;
            case 2: return h * 0.1f;
            case 3: return h * 0.18f;
            default: return h / 2f;
        }
    }

    /** A primary button body (accent gradient, glow, notch beam). f = hover 0..1. */
    public static void primary(float x, float y, float w, float h, float f) {
        float r = buttonR(h);
        Shape.shadow(x, y + 2, w, h, r, 7, Theme.alpha(lo(), 0x50 + Math.round(0x30 * f)));
        Shape.box(x, y, w, h, r, RenderUtil.lerpColor(hi(), 0xFFFFFFFF, 0.15f * f), lo(), 0.5f, Theme.alpha(soft(), 0x80));
        if (index(BUTTONS, s().lookButtons) == 3) Shape.box(x + r, y + h - 1.6f, w - r * 2, 1f, 0.5f, Theme.alpha(ink(), 0x70));
    }

    /** A glass (secondary) button body. */
    public static void secondary(float x, float y, float w, float h, float f) {
        Shape.box(x, y, w, h, buttonR(h), Theme.alpha(0xFFFFFF, 0x14 + Math.round(0x18 * f)), Theme.alpha(0xFFFFFF, 0x0A + Math.round(0x14 * f)), 0.5f, 0x26FFFFFF);
    }

    /**
     * A card: glass fill, the chosen style (raised = soft shadow, flat, outline = no fill) and edge (hairline border,
     * accent glow, none). on = selected/enabled amount, f = hover.
     */
    public static void card(float x, float y, float w, float h, float radius, float on, float f) {
        float r = r(radius);
        int style = index(CARDS, s().lookCards), edge = index(EDGES, s().lookEdges);
        if (style == 0) Shape.shadow(x, y + 3, w, h, r, 9, on > 0.02f ? Theme.alpha(lo(), Math.round(0x34 * on)) : Theme.alpha(0x000000, Math.round(0x30 + 0x28 * f)));
        if (edge == 1 && on > 0.02f) Shape.shadow(x, y, w, h, r, 6, Theme.alpha(hi(), Math.round(0x50 * on)));
        int top = style == 2 ? Theme.alpha(0xFFFFFF, Math.round(0x08 * f)) : RenderUtil.lerpColor(RenderUtil.lerpColor(0x10FFFFFF, 0x1CFFFFFF, f), Theme.alpha(hi(), 0x2A + Math.round(0x12 * f)), on);
        int bottom = style == 2 ? 0 : RenderUtil.lerpColor(0x06FFFFFF, 0x0CFFFFFF, f);
        int line = RenderUtil.lerpColor(RenderUtil.lerpColor(0x1CFFFFFF, 0x44FFFFFF, f), Theme.alpha(soft(), 0x90 + Math.round(0x30 * f)), on);
        float bw = edge == 2 && style != 2 ? 0 : style == 2 ? 0.8f : 0.6f;
        Shape.box(x, y, w, h, r, top, bottom, bw, line);
        if (edge == 0 && style != 2) Shape.box(x + r * 0.7f, y + 0.6f, w - r * 1.4f, 0.5f, 0.25f, Theme.alpha(0xFFFFFF, Math.round(0x20 + 0x1C * f)));
    }

    /** An on/off control drawn w x h at (x, y); a = on amount, f = hover. */
    public static void toggle(float x, float y, float w, float h, float a, float f) {
        int style = index(TOGGLES, s().lookToggles);
        int off = RenderUtil.lerpColor(0x26FFFFFF, 0x38FFFFFF, f);
        if (style == 2) {        // dot: a ring that fills
            float rr = h / 2f, cx = x + w - rr, cy = y + h / 2f;
            if (a > 0.02f) Shape.glow(cx, cy, rr * 0.7f, 4, Theme.alpha(lo(), Math.round(0x70 * a)));
            Shape.circle(cx, cy, rr, RenderUtil.lerpColor(0x10FFFFFF, hi(), a), RenderUtil.lerpColor(0x10FFFFFF, lo(), a), 0.8f, RenderUtil.lerpColor(0x60FFFFFF, soft(), a));
            if (a > 0.5f) Icons.check(cx, cy, ink());
            return;
        }
        float r = style == 1 ? Math.min(h * 0.28f, r(4)) : h / 2f;
        int track = RenderUtil.lerpColor(off, lo(), a);
        if (a > 0.02f) Shape.shadow(x, y + 1, w, h, r, 4, Theme.alpha(lo(), Math.round(0x70 * a)));
        Shape.box(x, y, w, h, r, RenderUtil.lerpColor(off, hi(), a), track, 0, 0);
        float kr = h / 2f - 1.6f, kx = x + h / 2f + (w - h) * a, ky = y + h / 2f;
        if (style == 1) {
            float kw = kr * 2, kh = kr * 2;
            Shape.box(kx - kw / 2f, ky - kh / 2f, kw, kh, Math.max(0.5f, r - 1.6f), 0xFFFFFFFF);
        } else {
            Shape.shadow(kx - kr, ky - kr + 0.6f, kr * 2, kr * 2, kr, 1.5f, 0x50000000);
            Shape.circle(kx, ky, kr, 0xFFFFFFFF);
        }
    }
}
