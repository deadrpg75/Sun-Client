package com.vortexclient.gui;

/** Small vector icons drawn with {@link RenderUtil}, centred on (cx, cy), about 8 units across. */
public final class Icons {
    private Icons() {}

    private static void line(float x1, float y1, float x2, float y2, float t, int c) {
        float dx = x2 - x1, dy = y2 - y1, len = (float) Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) (len * 2));
        for (int i = 0; i <= steps; i++) {
            float k = i / (float) steps;
            RenderUtil.circle(x1 + dx * k, y1 + dy * k, t / 2f, c);
        }
    }

    public static void arrowLeft(float cx, float cy, int c) {
        line(cx - 3, cy, cx + 3, cy, 1.2f, c);
        line(cx - 3, cy, cx - 0.5f, cy - 2.5f, 1.2f, c);
        line(cx - 3, cy, cx - 0.5f, cy + 2.5f, 1.2f, c);
    }

    public static void chevronRight(float cx, float cy, int c) {
        line(cx - 1.2f, cy - 3, cx + 1.8f, cy, 1.2f, c);
        line(cx + 1.8f, cy, cx - 1.2f, cy + 3, 1.2f, c);
    }

    public static void chevronLeft(float cx, float cy, int c) {
        line(cx + 1.2f, cy - 3, cx - 1.8f, cy, 1.2f, c);
        line(cx - 1.8f, cy, cx + 1.2f, cy + 3, 1.2f, c);
    }

    /** Three bars: "configure". */
    public static void menu(float cx, float cy, int c) {
        for (int i = -1; i <= 1; i++) RenderUtil.roundedRect(cx - 3.5f, cy + i * 2.6f - 0.6f, 7, 1.2f, 0.6f, c);
    }

    public static void gear(float cx, float cy, int c, int bg) {
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8;
            RenderUtil.circle(cx + (float) Math.cos(a) * 3.3f, cy + (float) Math.sin(a) * 3.3f, 1.1f, c);
        }
        RenderUtil.circle(cx, cy, 3.1f, c);
        RenderUtil.circle(cx, cy, 1.3f, bg);
    }

    public static void plus(float cx, float cy, int c) {
        RenderUtil.roundedRect(cx - 3.5f, cy - 0.6f, 7, 1.2f, 0.6f, c);
        RenderUtil.roundedRect(cx - 0.6f, cy - 3.5f, 1.2f, 7, 0.6f, c);
    }

    public static void close(float cx, float cy, int c) {
        line(cx - 2.6f, cy - 2.6f, cx + 2.6f, cy + 2.6f, 1.2f, c);
        line(cx - 2.6f, cy + 2.6f, cx + 2.6f, cy - 2.6f, 1.2f, c);
    }

    public static void check(float cx, float cy, int c) {
        line(cx - 3, cy, cx - 1, cy + 2.2f, 1.3f, c);
        line(cx - 1, cy + 2.2f, cx + 3, cy - 2.2f, 1.3f, c);
    }

    public static void search(float cx, float cy, int c) {
        RenderUtil.arc(cx - 0.8f, cy - 0.8f, 2.6f, 1.1f, 0, 360, c);
        line(cx + 1.2f, cy + 1.2f, cx + 3.2f, cy + 3.2f, 1.2f, c);
    }

    public static void person(float cx, float cy, int c) {
        RenderUtil.circle(cx, cy - 2, 1.9f, c);
        RenderUtil.roundedRect(cx - 3.2f, cy + 0.8f, 6.4f, 3.2f, 1.6f, c);
    }

    public static void people(float cx, float cy, int c) {
        RenderUtil.circle(cx - 2, cy - 1.8f, 1.6f, c);
        RenderUtil.circle(cx + 2.2f, cy - 1.8f, 1.6f, c);
        RenderUtil.roundedRect(cx - 4.6f, cy + 0.8f, 5, 3, 1.5f, c);
        RenderUtil.roundedRect(cx - 0.2f, cy + 0.8f, 5, 3, 1.5f, c);
    }

    public static void sliders(float cx, float cy, int c) {
        RenderUtil.rect(cx - 3.5f, cy - 2.6f, 7, 1, c);
        RenderUtil.rect(cx - 3.5f, cy + 1.6f, 7, 1, c);
        RenderUtil.circle(cx + 1.2f, cy - 2.1f, 1.5f, c);
        RenderUtil.circle(cx - 1.4f, cy + 2.1f, 1.5f, c);
    }

    /** Puzzle-ish block: "mods". */
    public static void blocks(float cx, float cy, int c) {
        RenderUtil.roundedRect(cx - 3.6f, cy - 3.6f, 3.2f, 3.2f, 0.8f, c);
        RenderUtil.roundedRect(cx + 0.4f, cy - 3.6f, 3.2f, 3.2f, 0.8f, c);
        RenderUtil.roundedRect(cx - 3.6f, cy + 0.4f, 3.2f, 3.2f, 0.8f, c);
        RenderUtil.roundedRect(cx + 0.4f, cy + 0.4f, 3.2f, 3.2f, 0.8f, c);
    }

    /** The Vortex mark: two offset arcs and a dot. */
    public static void vortex(float cx, float cy, float r, int c) {
        RenderUtil.arc(cx, cy, r, Math.max(1f, r * 0.2f), 30, 270, c);
        RenderUtil.arc(cx, cy, r * 0.58f, Math.max(1f, r * 0.2f), 150, 270, c);
        RenderUtil.circle(cx, cy, r * 0.2f, c);
    }

    /** Small anvil-ish shape for "Forge". */
    public static void forge(float cx, float cy, int c) {
        RenderUtil.roundedRect(cx - 4, cy - 2.6f, 8, 2.4f, 0.6f, c);
        RenderUtil.rect(cx - 1.4f, cy - 0.4f, 2.8f, 2.4f, c);
        RenderUtil.roundedRect(cx - 3, cy + 2, 6, 1.6f, 0.6f, c);
    }

    public static void resize(float cx, float cy, int c) {
        line(cx - 2.6f, cy + 2.6f, cx + 2.6f, cy - 2.6f, 1.1f, c);
        line(cx + 0.2f, cy + 2.6f, cx + 2.6f, cy + 0.2f, 1.1f, c);
    }
}
