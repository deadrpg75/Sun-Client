package com.vortexclient.cosmetic;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Point2D;

/** Drawing helpers for cosmetic art: shapes, gradients, glow and noise, all resolution independent. */
public final class Paint {
    private Paint() {}

    public static Color c(int argb) { return new Color(argb, true); }

    public static Color c(int rgb, int alpha) { return new Color((Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF), true); }

    public static int mix(int a, int b, float k) { return Mesh.lerp(a | 0xFF000000, b | 0xFF000000, k); }

    public static int dark(int c, float k) { return Mesh.shade(c | 0xFF000000, k); }

    public static void vGrad(Graphics2D g, float x, float y, float w, float h, int top, int bottom) {
        g.setPaint(new GradientPaint(0, y, c(top), 0, y + h, c(bottom)));
        g.fill(new java.awt.geom.Rectangle2D.Float(x, y, w, h));
    }

    public static void hGrad(Graphics2D g, float x, float y, float w, float h, int left, int right) {
        g.setPaint(new GradientPaint(x, 0, c(left), x + w, 0, c(right)));
        g.fill(new java.awt.geom.Rectangle2D.Float(x, y, w, h));
    }

    /** A soft glow: colour in the middle fading to nothing at radius r. */
    public static void glow(Graphics2D g, float cx, float cy, float r, int rgb, int alpha) {
        if (r <= 0) return;
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r, new float[]{0, 0.35f, 1},
                new Color[]{c(rgb, alpha), c(rgb, alpha / 3), c(rgb, 0)}));
        g.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }

    public static void radial(Graphics2D g, float cx, float cy, float r, int inner, int outer) {
        g.setPaint(new RadialGradientPaint(new Point2D.Float(cx, cy), r, new float[]{0, 1}, new Color[]{c(inner), c(outer)},
                MultipleGradientPaint.CycleMethod.NO_CYCLE));
        g.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }

    public static void disc(Graphics2D g, float cx, float cy, float r, int argb) {
        g.setPaint(c(argb));
        g.fill(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }

    public static void ring(Graphics2D g, float cx, float cy, float r, float width, int argb) {
        g.setPaint(c(argb));
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Ellipse2D.Float(cx - r, cy - r, r * 2, r * 2));
    }

    public static void line(Graphics2D g, float x0, float y0, float x1, float y1, float width, int argb) {
        g.setPaint(c(argb));
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Float(x0, y0, x1, y1));
    }

    public static void stroke(Graphics2D g, Shape s, float width, int argb) {
        g.setPaint(c(argb));
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(s);
    }

    public static void fill(Graphics2D g, Shape s, int argb) { g.setPaint(c(argb)); g.fill(s); }

    public static GeneralPath star(float cx, float cy, float r1, float r2, int points, float rot) {
        GeneralPath p = new GeneralPath();
        for (int i = 0; i < points * 2; i++) {
            double a = rot + Math.PI * i / points - Math.PI / 2;
            float r = i % 2 == 0 ? r1 : r2;
            float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
            if (i == 0) p.moveTo(x, y); else p.lineTo(x, y);
        }
        p.closePath();
        return p;
    }

    public static GeneralPath heart(float cx, float cy, float s) {
        GeneralPath p = new GeneralPath();
        p.moveTo(cx, cy + s * 0.9f);
        p.curveTo(cx - s * 1.3f, cy + s * 0.1f, cx - s * 0.9f, cy - s * 0.95f, cx, cy - s * 0.35f);
        p.curveTo(cx + s * 0.9f, cy - s * 0.95f, cx + s * 1.3f, cy + s * 0.1f, cx, cy + s * 0.9f);
        p.closePath();
        return p;
    }

    /** A leaf or petal pointing along {@code angle}, length l, width w. */
    public static GeneralPath leaf(float cx, float cy, float l, float w, double angle) {
        GeneralPath p = new GeneralPath();
        p.moveTo(-l / 2, 0);
        p.quadTo(0, -w, l / 2, 0);
        p.quadTo(0, w, -l / 2, 0);
        p.closePath();
        AffineTransform t = new AffineTransform();
        t.translate(cx, cy);
        t.rotate(angle);
        p.transform(t);
        return p;
    }

    /** A five-petal flower. */
    public static void flower(Graphics2D g, float cx, float cy, float r, int petal, int centre, double rot) {
        for (int i = 0; i < 5; i++) {
            double a = rot + Math.PI * 2 * i / 5;
            float px = cx + (float) Math.cos(a) * r * 0.55f, py = cy + (float) Math.sin(a) * r * 0.55f;
            fill(g, leaf(px, py, r * 1.05f, r * 0.62f, a), petal);
        }
        disc(g, cx, cy, r * 0.28f, centre);
    }

    // ------------------------------------------------------------------ noise (same pattern at every resolution)

    private static float hash(int x, int y, int seed) {
        int h = x * 374761393 + y * 668265263 + seed * 1442695041;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    public static float noise(float x, float y, int seed) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y);
        float fx = x - xi, fy = y - yi;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        float a = hash(xi, yi, seed), b = hash(xi + 1, yi, seed), c = hash(xi, yi + 1, seed), d = hash(xi + 1, yi + 1, seed);
        return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
    }

    public static float fbm(float x, float y, int octaves, int seed) {
        float sum = 0, amp = 0.5f, f = 1;
        for (int i = 0; i < octaves; i++) { sum += amp * noise(x * f, y * f, seed + i * 31); f *= 2; amp *= 0.5f; }
        return sum;
    }

    /** Deterministic random number in 0..1 for an index. */
    public static float rnd(int i, int seed) { return hash(i, i * 7 + 3, seed); }

    public static int scaleRgb(int c, float k) {
        int r = Math.max(0, Math.min(255, (int) (((c >> 16) & 255) * k)));
        int g = Math.max(0, Math.min(255, (int) (((c >> 8) & 255) * k)));
        int b = Math.max(0, Math.min(255, (int) ((c & 255) * k)));
        return (c & 0xFF000000) | r << 16 | g << 8 | b;
    }

    /**
     * Fine woven cloth over a rectangle of the image (in units of {@code unit} pixels): threads about 1/12 of a unit
     * apart with a little fibre noise. Pixels outside the rectangle are left alone.
     */
    public static void weave(int[] px, int w, int h, float unit, float x0, float y0, float x1, float y1, float strength) {
        int ax = Math.max(0, (int) (x0 * unit)), ay = Math.max(0, (int) (y0 * unit)), bx = Math.min(w, (int) Math.ceil(x1 * unit)), by = Math.min(h, (int) Math.ceil(y1 * unit));
        float f = (float) (Math.PI * 2 * 12 / unit);
        for (int y = ay; y < by; y++) {
            float sy = (float) Math.sin(y * f);
            for (int x = ax; x < bx; x++) {
                int c = px[y * w + x];
                if ((c >>> 24) == 0) continue;
                float sx = (float) Math.sin(x * f);
                float over = ((int) (x * 12 / unit) + (int) (y * 12 / unit)) % 2 == 0 ? sx : sy;
                float fib = noise(x * 48f / unit, y * 6f / unit, 5) - 0.5f;
                float k = 1 + strength * (0.55f * over * over - 0.25f + fib * 0.35f);
                px[y * w + x] = scaleRgb(c, k);
            }
        }
    }

    /** Knitted stitches (rows of little Vs), {@code per} stitches across one unit. */
    public static void knit(int[] px, int w, int h, float unit, float per, float strength) {
        float cell = unit / per;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = px[y * w + x];
                if ((c >>> 24) == 0) continue;
                float cx = x / cell, cy = y / (cell * 0.8f);
                float fx = cx - (float) Math.floor(cx), fy = cy - (float) Math.floor(cy);
                // two slanted loops per stitch
                float side = fx < 0.5f ? fx * 2 : (1 - fx) * 2;
                float v = (float) Math.sin(Math.PI * Math.min(1, Math.abs(fy - side * 0.45f) * 1.6f));
                float edge = Math.abs(fx - 0.5f) < 0.04f ? -0.35f : 0;
                float k = 1 + strength * (0.35f * v - 0.18f + edge + (noise(x / cell * 3, y / cell * 3, 9) - 0.5f) * 0.2f);
                px[y * w + x] = scaleRgb(c, k);
            }
        }
    }

    /** Fine grain over everything (keeps big flat areas from looking plastic). */
    public static void grain(int[] px, int w, int h, float unit, float strength, int seed) {
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = px[y * w + x];
                if ((c >>> 24) == 0) continue;
                float n = fbm(x * 24f / unit, y * 24f / unit, 2, seed) - 0.5f;
                px[y * w + x] = scaleRgb(c, 1 + n * strength);
            }
        }
    }
}
