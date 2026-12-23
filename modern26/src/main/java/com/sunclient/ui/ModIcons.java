package com.sunclient.ui;

/** Line icons for the Solar Mods cards, chosen by module id. Drawn on a 20 x 20 grid centred on the icon. */
public final class ModIcons {
    private ModIcons() {}

    private static float cx, cy, s;
    private static int c;

    private static void p(boolean closed, float... v) {
        float[] o = new float[v.length];
        for (int i = 0; i < v.length; i += 2) { o[i] = cx + v[i] * s; o[i + 1] = cy + v[i + 1] * s; }
        RenderUtil.poly(o, closed, 1.5f * s, c);
    }

    private static void arc(float x, float y, float r, float a0, float a1) {
        int n = Math.max(6, (int) (Math.abs(a1 - a0) / 12));
        boolean full = Math.abs(a1 - a0) >= 360;
        float[] v = new float[(full ? n : n + 1) * 2];
        for (int i = 0; i < v.length / 2; i++) {
            double a = Math.toRadians(a0 + (a1 - a0) * i / n);
            v[i * 2] = x + (float) Math.cos(a) * r;
            v[i * 2 + 1] = y + (float) Math.sin(a) * r;
        }
        p(full, v);
    }

    private static void circle(float x, float y, float r) { arc(x, y, r, 0, 360); }

    private static void dot(float x, float y, float r) { RenderUtil.circle(cx + x * s, cy + y * s, r * s, c); }

    private static void box(float x, float y, float w, float h, float r) {
        RenderUtil.roundedOutline(cx + x * s, cy + y * s, w * s, h * s, r * s, 1.5f * s, c);
    }

    private static void fill(float x, float y, float w, float h, float r) {
        RenderUtil.roundedRect(cx + x * s, cy + y * s, w * s, h * s, r * s, c);
    }

    private static void word(String t, float size) {
        Text.centered(t, cx, cy - Text.height(size * s) / 2f, size * s, Text.BOLD, c);
    }

    private static void note() {
        dot(-4.5f, 6, 2.6f); dot(5, 4.5f, 2.6f);
        p(false, -2.4f, 6, -2.4f, -6, 7.1f, -8, 7.1f, 4.5f);
    }

    private static void speech() { p(true, -8, -7, 8, -7, 8, 4, 0, 4, -4, 8, -4, 4, -8, 4); }

    private static void cube() {
        p(true, 0, -8, 7.5f, -4, 7.5f, 4, 0, 8, -7.5f, 4, -7.5f, -4);
        p(false, -7.5f, -4, 0, 0, 7.5f, -4);
        p(false, 0, 0, 0, 8);
    }

    private static void shield() { p(true, 0, -8.5f, 7, -6, 7, 0, 4.5f, 5, 0, 8.5f, -4.5f, 5, -7, 0, -7, -6); }

    private static void bolt() { p(true, 2, -9, -6, 1.5f, -0.5f, 1.5f, -2, 9, 6, -2, 0.5f, -2); }

    /** {@code half}: half the icon's size in GUI units. */
    public static void draw(com.sunclient.module.Module m, float x, float y, float half, int color) {
        fallback = m.iconKey();
        draw(m.getId(), x, y, half, color);
    }

    private static String fallback = "solar";

    public static void draw(String id, float x, float y, float half, int color) {
        cx = x; cy = y; s = half / 10f; c = color;
        if (id.equals("ui_lock")) { box(-6, -1, 12, 9, 1.5f); p(false, -3.5f, -1, -3.5f, -4.5f, -2, -7, 0, -7.8f, 2, -7, 3.5f, -4.5f, 3.5f, -1); dot(0, 3.5f, 1.4f); }
        else if (id.equals("ui_unlock")) { box(-6, -1, 12, 9, 1.5f); p(false, -3.5f, -1, -3.5f, -4.5f, -2, -7, 0, -7.8f, 2, -7, 3.4f, -5); dot(0, 3.5f, 1.4f); }
        else if (id.equals("ui_eye") || id.equals("ui_eye_off")) {
            p(true, -9, 0, -6, -3.6f, -2.5f, -5.4f, 0, -5.8f, 2.5f, -5.4f, 6, -3.6f, 9, 0, 6, 3.6f, 2.5f, 5.4f, 0, 5.8f, -2.5f, 5.4f, -6, 3.6f);
            circle(0, 0, 2.4f);
            if (id.equals("ui_eye_off")) p(false, -8, -8, 8, 8);
        }
        else if (id.equals("ui_trash")) { p(false, -7.5f, -5.5f, 7.5f, -5.5f); p(false, -2.5f, -5.5f, -2.5f, -8, 2.5f, -8, 2.5f, -5.5f); p(true, -5.8f, -5.5f, 5.8f, -5.5f, 5, 8.2f, -5, 8.2f); p(false, -1.8f, -1.8f, -1.8f, 4.6f); p(false, 1.8f, -1.8f, 1.8f, 4.6f); }
        else if (has(id, "fps_boost")) bolt();
        else if (id.equals("fps")) { arc(0, 3, 8.5f, 180, 360); p(false, 0, 3, 4, -2.5f); dot(0, 3, 1.6f); p(false, -8.5f, 6, 8.5f, 6); }
        else if (id.equals("cps")) { box(-5.5f, -8.5f, 11, 17, 5.5f); p(false, 0, -8, 0, -2); }
        else if (has(id, "keystrokes")) { box(-2.75f, -8, 5.5f, 5.5f, 1.2f); box(-9.3f, -0.8f, 5.5f, 5.5f, 1.2f); box(-2.75f, -0.8f, 5.5f, 5.5f, 1.2f); box(3.8f, -0.8f, 5.5f, 5.5f, 1.2f); fill(-6, 7, 12, 1.5f, 0.7f); }
        else if (has(id, "shield")) shield();
        else if (has(id, "armor")) p(true, -3.5f, -8, -9, -5.5f, -8, -0.5f, -5.5f, -1, -5.5f, 8, 5.5f, 8, 5.5f, -1, 8, -0.5f, 9, -5.5f, 3.5f, -8, 0, -5.5f);
        else if (has(id, "potion")) { p(true, -2.2f, -8, 2.2f, -8, 2.2f, -2.5f, 6.5f, 4, 5, 8, -5, 8, -6.5f, 4, -2.2f, -2.5f); p(false, -5, 3, 5, 3); }
        else if (id.equals("ping")) { fill(-8, 3, 3, 5, 1); fill(-3.2f, 0, 3, 8, 1); fill(1.6f, -4, 3, 12, 1); fill(6.2f, -8, 3, 16, 1); }
        else if (has(id, "coord")) { arc(0, -2, 6, 150, 390); p(false, -5.2f, 1, 0, 8.5f, 5.2f, 1); circle(0, -2, 2); }
        else if (id.equals("clock") || has(id, "session")) { circle(0, 0, 8.3f); p(false, 0, -5, 0, 0, 3.8f, 2.2f); }
        else if (has(id, "skybeat")) { note(); arc(0, 0, 10, 200, 250); arc(0, 0, 10, 20, 70); }
        else if (id.equals("music")) note();
        else if (has(id, "combo")) { p(false, -8, -8, 6, 6); p(false, 8, -8, -6, 6); p(false, 2.5f, 7, 7, 2.5f); p(false, -2.5f, 7, -7, 2.5f); }
        else if (has(id, "reach")) { p(false, -9, 0, 9, 0); p(false, -5.5f, -3.5f, -9, 0, -5.5f, 3.5f); p(false, 5.5f, -3.5f, 9, 0, 5.5f, 3.5f); }
        else if (has(id, "direction")) { circle(0, 0, 8.5f); p(true, 4, -4, 1.4f, 1.4f, -4, 4, -1.4f, -1.4f); }
        else if (id.equals("speed") || has(id, "sprint")) { p(false, -7, -6, -1, 0, -7, 6); p(false, 1, -6, 7, 0, 1, 6); }
        else if (has(id, "memory")) { box(-5.5f, -5.5f, 11, 11, 1.5f); for (int i = -1; i <= 1; i++) { p(false, i * 3.5f, -9, i * 3.5f, -6); p(false, i * 3.5f, 6, i * 3.5f, 9); p(false, -9, i * 3.5f, -6, i * 3.5f); p(false, 6, i * 3.5f, 9, i * 3.5f); } }
        else if (has(id, "server")) { box(-8, -7.5f, 16, 6.5f, 1.5f); box(-8, 1, 16, 6.5f, 1.5f); dot(-4.8f, -4.2f, 1); dot(-4.8f, 4.2f, 1); }
        else if (id.equals("day") || has(id, "day_")) { box(-8, -6.5f, 16, 14.5f, 1.8f); p(false, -8, -2, 8, -2); p(false, -4, -9, -4, -5); p(false, 4, -9, 4, -5); }
        else if (has(id, "pack")) { box(-8, -3, 16, 11, 1.2f); p(true, -9, -7.5f, 9, -7.5f, 9, -3, -9, -3); p(false, -2.5f, 1, 2.5f, 1); }
        else if (has(id, "scoreboard")) { box(-8, -8, 16, 16, 1.8f); for (int i = 0; i < 3; i++) { fill(-5, -4.6f + i * 4, 5, 1.4f, 0.6f); fill(3, -4.6f + i * 4, 2, 1.4f, 0.6f); } }
        else if (has(id, "inventory")) for (int i = 0; i < 9; i++) box(-8.5f + (i % 3) * 6, -8.5f + (i / 3) * 6, 5, 5, 1);
        else if (has(id, "totem")) { box(-8, -8, 12, 12, 1.5f); p(false, 6.5f, -3, 8, -3, 8, 8, -3, 8, -3, 6.5f); }
        else if (has(id, "cooldown")) { arc(0, 0, 8, -90, 200); p(false, 0, -4.5f, 0, 0, 4, 0); }
        else if (id.equals("zoom")) { circle(-1.8f, -1.8f, 6.2f); p(false, 2.8f, 2.8f, 8.5f, 8.5f); }
        else if (has(id, "fullbright")) { circle(0, 0, 3.8f); for (int i = 0; i < 8; i++) { double a = Math.PI / 4 * i; float x1 = (float) Math.cos(a), y1 = (float) Math.sin(a); p(false, x1 * 6.5f, y1 * 6.5f, x1 * 9, y1 * 9); } }
        else if (has(id, "target_crosshair")) { circle(0, 0, 7.5f); circle(0, 0, 3.2f); dot(0, 0, 1); }
        else if (has(id, "crosshair")) { p(false, 0, -9, 0, -3); p(false, 0, 3, 0, 9); p(false, -9, 0, -3, 0); p(false, 3, 0, 9, 0); }
        else if (has(id, "hit_color")) { arc(0, 2.2f, 5.8f, -28, 208); p(false, -5.1f, -0.5f, 0, -9, 5.1f, -0.5f); }
        else if (has(id, "hitbox")) { box(-8, -8, 16, 16, 0.5f); circle(0, -2.5f, 2.4f); arc(0, 6, 4, 180, 360); }
        else if (has(id, "block_outline")) cube();
        else if (has(id, "physics")) { p(false, 0, -9, 0, 3.5f); p(false, -4.5f, -1, 0, 3.5f, 4.5f, -1); p(false, -8, 8, 8, 8); }
        else if (has(id, "sorter")) { p(false, -4, 8, -4, -8); p(false, -7.5f, -4.5f, -4, -8, -0.5f, -4.5f); p(false, 4, -8, 4, 8); p(false, 0.5f, 4.5f, 4, 8, 7.5f, 4.5f); }
        else if (has(id, "skybeat")) { circle(0, 3, 5); p(false, -9, 3, 9, 3); dot(-5, -6, 1.2f); dot(4, -7, 1.2f); }
        else if (has(id, "rewind")) { arc(0, 0, 8, -60, 230); p(false, -4.5f, -9, -4.2f, -4.6f, 0.2f, -5.2f); p(false, 0, -3.5f, 0, 0, 3, 2); }
        else if (has(id, "recorder")) { circle(0, 0, 8.5f); dot(0, 0, 4); }
        else if (has(id, "font")) word("Aa", 13);
        else if (has(id, "hurt")) p(true, 0, 8, -8, 0, -8, -4, -5, -7, -2, -6.5f, 0, -4, 2, -6.5f, 5, -7, 8, -4, 8, 0);
        else if (has(id, "fire")) p(true, 0, -9, 5.5f, -2.5f, 6.5f, 3, 3.5f, 8, -3.5f, 8, -6.5f, 3, -5, -1, -2.5f, 1);
        else if (has(id, "time_changer")) { arc(0, 3, 5, 180, 360); p(false, -9, 3, 9, 3); p(false, -5, 7, 5, 7); p(false, 0, -7.5f, 0, -5); p(false, -7.5f, -4.5f, -5.8f, -2.8f); p(false, 7.5f, -4.5f, 5.8f, -2.8f); }
        else if (has(id, "weather")) { p(false, -5.5f, 6, 6, 6); arc(6, 2.5f, 3.5f, -100, 90); arc(-5.5f, 2.2f, 3.8f, 90, 260); arc(0, -1.5f, 5.6f, 190, 350); }
        else if (has(id, "timestamps")) { speech(); p(false, 0, -4.5f, 0, -1.2f, 2.8f, -1.2f); }
        else if (id.equals("chat") || has(id, "chat_")) { speech(); fill(-5, -4, 10, 1.4f, 0.7f); fill(-5, -0.8f, 6, 1.4f, 0.7f); }
        else if (has(id, "auto_gg")) word("GG", 13);
        else if (has(id, "tnt")) { circle(-1, 2, 6.5f); p(false, 3, -3, 6, -6.5f, 8.5f, -6); dot(8.5f, -8, 1.2f); }
        else if (has(id, "particles")) { for (int[] a : new int[][]{{0, 0, 6}, {-6, -6, 3}, {6, 5, 3}}) { p(false, a[0], a[1] - a[2], a[0], a[1] + a[2]); p(false, a[0] - a[2], a[1], a[0] + a[2], a[1]); } }
        else if (has(id, "nametag")) { box(-9, -5, 18, 10, 2); fill(-5, -0.7f, 10, 1.4f, 0.7f); }
        else if (has(id, "hand_view")) { p(true, -3, 8.5f, -7, 2, -5, 1, -3, 3, -3, -8, -0.5f, -8, -0.5f, -2, 6.5f, -0.5f, 6, 5, 4, 8.5f); }
        else RenderUtil.icon(fallback, x - half, y - half, half * 2, color);
    }

    private static boolean has(String id, String part) { return id.contains(part); }
}
