package com.vortexclient.gui.font;

import com.vortexclient.gui.Theme;

/**
 * Minecraft's own menus drawn with sharp Inter instead of the 8-pixel bitmap font (see MixinFontRenderer).
 * Lines up with the vanilla font: same baseline (7 units below y), § colour codes and bold, vanilla shadows.
 */
public final class MenuFont {
    private static final float SIZE = 8.2f;
    private static final int[] CODES = new int[16];
    static {
        for (int i = 0; i < 16; i++) {
            int j = (i >> 3 & 1) * 85;
            int r = (i >> 2 & 1) * 170 + j, g = (i >> 1 & 1) * 170 + j, b = (i & 1) * 170 + j;
            if (i == 6) r += 85;
            CODES[i] = (r << 16) | (g << 8) | b;
        }
    }

    private MenuFont() {}

    private static TTF regular() { return TTF.medium(SIZE); }
    private static TTF bold() { return TTF.bold(SIZE); }

    public static boolean canDraw(String s) { return s != null && regular().canDisplay(s); }

    public static float width(String s) {
        if (s == null) return 0;
        float w = 0;
        boolean isBold = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                char k = Character.toLowerCase(s.charAt(++i));
                if (k == 'l') isBold = true;
                else if (k == 'r' || "0123456789abcdef".indexOf(k) >= 0) isBold = false;
                continue;
            }
            w += (isBold ? bold() : regular()).width(String.valueOf(c));
        }
        return w;
    }

    public static float charWidth(char c) { return regular().width(String.valueOf(c)); }

    /** Draws like FontRenderer.drawString; returns the end x like vanilla does. */
    public static int draw(String text, float x, float y, int color, boolean shadow) {
        if ((color & 0xFC000000) == 0) color |= 0xFF000000;
        if (Theme.hdHud && !Theme.hdMenus) color = hudColor(color);
        boolean light = Theme.remapActive;
        if (light) { color = Theme.remapText(color); shadow = false; }
        float top = y + 7 - regular().ascent();
        if (shadow) run(text, x + 0.55f, top + 0.55f, color, true, light);
        float end = run(text, x, top, color, false, light);
        return (int) Math.ceil(end);
    }

    /** HUD text: white text takes the mod's colour; everything gets its opacity. */
    private static int hudColor(int color) {
        com.vortexclient.module.mods.VortexFont f = com.vortexclient.module.mods.VortexFont.INSTANCE;
        if (f == null) return color;
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        if (r > 235 && g > 235 && b > 235) color = (color & 0xFF000000) | (f.color.argb() & 0xFFFFFF);
        int a = Math.round(((color >>> 24) & 0xFF) * f.opacity.getFloat() / 100f);
        return (a << 24) | (color & 0xFFFFFF);
    }

    private static float run(String s, float x, float y, int base, boolean shadow, boolean light) {
        int alpha = base & 0xFF000000;
        int color = base;
        boolean isBold = false;
        StringBuilder chunk = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                x += flush(chunk, x, y, color, isBold, shadow);
                char k = Character.toLowerCase(s.charAt(++i));
                int idx = "0123456789abcdef".indexOf(k);
                if (idx >= 0) {
                    int c2 = alpha | CODES[idx];
                    color = light ? Theme.remapText(c2) : c2;
                    isBold = false;
                } else if (k == 'l') {
                    isBold = true;
                } else if (k == 'r') {
                    color = base;
                    isBold = false;
                }
                continue;
            }
            chunk.append(c);
        }
        x += flush(chunk, x, y, color, isBold, shadow);
        return x;
    }

    private static float flush(StringBuilder chunk, float x, float y, int color, boolean isBold, boolean shadow) {
        if (chunk.length() == 0) return 0;
        String s = chunk.toString();
        chunk.setLength(0);
        int c = shadow ? ((color & 0xFCFCFC) >> 2) | (color & 0xFF000000) : color;
        return (isBold ? bold() : regular()).draw(s, x, y, c);
    }
}
