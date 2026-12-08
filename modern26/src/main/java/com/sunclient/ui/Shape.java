package com.sunclient.ui;

/**
 * Rounded boxes with vertical gradients, borders and soft shadows / glows (the 1.8.9 Shape calls). Drawn as
 * anti-aliased meshes through {@link RenderUtil}, so they batch and clip with the rest of the GUI.
 */
public final class Shape {
    private Shape() {}

    public static void box(float x, float y, float w, float h, float r, int color) { RenderUtil.shapeBox(x, y, w, h, r, color, color, 0, 0); }

    public static void box(float x, float y, float w, float h, float r, int top, int bottom, float bw, int border) {
        RenderUtil.shapeBox(x, y, w, h, r, top, bottom, bw, border);
    }

    public static void outline(float x, float y, float w, float h, float r, float bw, int color) { RenderUtil.shapeBox(x, y, w, h, r, 0, 0, bw, color); }

    public static void shadow(float x, float y, float w, float h, float r, float blur, int color) { RenderUtil.shapeShadow(x, y, w, h, r, blur, color); }

    public static void circle(float cx, float cy, float r, int color) { box(cx - r, cy - r, r * 2, r * 2, r, color); }

    public static void circle(float cx, float cy, float r, int top, int bottom, float bw, int border) {
        box(cx - r, cy - r, r * 2, r * 2, r, top, bottom, bw, border);
    }

    public static void glow(float cx, float cy, float r, float blur, int color) { shadow(cx - r, cy - r, r * 2, r * 2, r, blur, color); }
}
