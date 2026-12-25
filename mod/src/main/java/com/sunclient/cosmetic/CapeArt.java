package com.sunclient.cosmetic;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

import static com.sunclient.cosmetic.Paint.*;

/**
 * The capes, painted into the vanilla cape layout (64 x 32 units) at 4096 x 2048. The outside of the cape (the face
 * everyone else sees, and you in third person) is units (1, 1)-(11, 17); the inside is a quilted lining at (12, 1).
 * Each design is drawn in a 10 x 16 box with y = 0 at the shoulders.
 */
public final class CapeArt {
    private CapeArt() {}

    public static final int W = 4096, H = 2048;

    public static HiTex.Painter painter(final Cosmetic c) {
        return new HiTex.Painter() {
            public void paint(Graphics2D g, int w, int h) {
                float k = w / 64f;
                g.scale(k, h / 32f);
                int top = c.c(0), bottom = c.c(1), ink = c.c(2), accent = c.c(3);
                // edges and lining
                int trim = dark(bottom, 0.7f);
                vGrad(g, 0, 0, 23, 17.2f, trim, dark(trim, 0.8f));
                vGrad(g, 12, 1, 10, 16, dark(bottom, 0.55f), dark(bottom, 0.38f));
                g.setStroke(new BasicStroke(0.06f));
                for (float d = -16; d < 16; d += 1.25f) {          // quilting on the lining
                    line(g, 12 + d, 1, 12 + d + 16, 17, 0.05f, 0x22FFFFFF);
                    line(g, 22 - d, 1, 22 - d - 16, 17, 0.05f, 0x22FFFFFF);
                }
                // the outside
                Graphics2D d = (Graphics2D) g.create();
                d.translate(1, 1);
                d.clip(new Rectangle2D.Float(-0.02f, -0.02f, 10.04f, 16.04f));
                vGrad(d, 0, 0, 10, 16, top, bottom);
                design(d, c.style, top, bottom, ink, accent);
                // a thin stitched border round the outside
                d.setStroke(new BasicStroke(0.07f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1, new float[]{0.18f, 0.14f}, 0));
                d.setPaint(c(accent, 0x70));
                d.draw(new Rectangle2D.Float(0.35f, 0.35f, 9.3f, 15.3f));
                d.dispose();
            }

            public void post(int[] px, int w, int h) {
                float unit = w / 64f;
                Paint.weave(px, w, h, unit, 1, 1, 11, 17, c.style == 16 ? 0.05f : 0.09f);
                Paint.weave(px, w, h, unit, 12, 1, 22, 17, 0.12f);
                if (c.style == 10) nebula(px, w, h, unit);
                if (c.style == 22) magma(px, w, h, unit);
            }
        };
    }

    private static void design(Graphics2D g, int style, int top, int bottom, int ink, int accent) {
        switch (style) {
            case 1: dawn(g, ink, accent, bottom); break;
            case 2: dusk(g, ink, top); break;
            case 3: horizon(g, ink, bottom); break;
            case 4: blossom(g, ink, bottom); break;
            case 5: solstice(g, ink, accent); break;
            case 6: eclipse(g, ink, accent, top); break;
            case 7: ember(g, ink, accent); break;
            case 8: tide(g, ink, bottom); break;
            case 9: aurora(g, ink, accent); break;
            case 10: stars(g, 70, 0xFFFFFFFF, 1); break;
            case 11: phoenix(g, ink, accent); break;
            case 12: glacier(g, ink, accent); break;
            case 13: verdant(g, ink, accent, top); break;
            case 14: koi(g, ink, accent); break;
            case 15: thunder(g, ink, accent, top); break;
            case 16: royal(g, ink, accent, top); break;
            case 17: prism(g, ink); break;
            case 18: moonrise(g, ink, accent); break;
            case 19: constellation(g, ink, accent); break;
            case 20: mirage(g, ink, accent); break;
            case 21: coral(g, ink, accent); break;
            case 22: break;               // all in the pixel pass
            case 23: firstLight(g, ink); break;
            case 24: goldenSun(g, ink, accent); break;
            default: break;
        }
    }

    private static void sunRays(Graphics2D g, float cx, float cy, float r0, float r1, int n, float width, int col, double rot) {
        for (int i = 0; i < n; i++) {
            double a = rot + Math.PI * 2 * i / n;
            GeneralPath p = new GeneralPath();
            p.moveTo(cx + Math.cos(a - width) * r0, cy + Math.sin(a - width) * r0);
            p.lineTo(cx + Math.cos(a) * r1, cy + Math.sin(a) * r1);
            p.lineTo(cx + Math.cos(a + width) * r0, cy + Math.sin(a + width) * r0);
            p.closePath();
            fill(g, p, col);
        }
    }

    /** Season 1: a tall sky from night to dawn, the sun half over a row of folded hills. */
    private static void firstLight(Graphics2D g, int ink) {
        g.setPaint(new java.awt.LinearGradientPaint(0, 0, 0, 10.6f, new float[]{0, 0.42f, 0.74f, 1},
                new java.awt.Color[]{c(0x1E2258), c(0x7A3F8E), c(0xF0736A), c(0xFFCF8A)}));
        g.fill(new Rectangle2D.Float(0, 0, 10, 10.7f));
        java.awt.Shape clip = g.getClip();
        g.clip(new Rectangle2D.Float(0, 0, 10, 5));
        stars(g, 46, 0xD0FFFFFF, 31);
        g.setClip(clip);
        glow(g, 5, 9.6f, 5.4f, 0xFFE8B8, 0xC0);
        sunRays(g, 5, 9.6f, 2.7f, 7.6f, 16, 0.045f, c(ink, 0x58).getRGB(), -Math.PI / 2);
        radial(g, 5, 9.6f, 2.3f, 0xFFFFFFFF, ink | 0xFF000000);
        int[] hill = {0xC2596E, 0x8A3F6E, 0x55305F, 0x2A1F48};
        for (int i = 0; i < 4; i++) {
            GeneralPath p = new GeneralPath();
            float y = 9.9f + i * 1.45f;
            p.moveTo(0, y);
            for (float x = 0; x <= 10.01f; x += 0.2f) p.lineTo(x, y + Math.sin(x * (0.75 + i * 0.16) + i * 2.1) * 0.55 + Math.sin(x * 2.1 + i) * 0.14);
            p.lineTo(10, 16.1); p.lineTo(0, 16.1); p.closePath();
            fill(g, p, hill[i] | 0xFF000000);
            stroke(g, p, 0.05f, c(ink, 0x70 - i * 0x18).getRGB());
        }
    }

    /** The grand prize: an engraved sun with straight and waved rays inside a double ring. */
    private static void goldenSun(Graphics2D g, int ink, int accent) {
        stars(g, 54, 0xB0FFE8B0, 37);
        glow(g, 5, 7.2f, 6.2f, ink, 0x90);
        sunRays(g, 5, 7.2f, 2.05f, 4.35f, 8, 0.17f, ink | 0xFF000000, -Math.PI / 2);
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * (i + 0.5) / 8 - Math.PI / 2;
            GeneralPath w = new GeneralPath();
            for (int j = 0; j <= 14; j++) {
                double r = 2.1 + j * 0.13, o = Math.sin(j * 0.9) * 0.16;
                double x = 5 + Math.cos(a) * r - Math.sin(a) * o, y = 7.2 + Math.sin(a) * r + Math.cos(a) * o;
                if (j == 0) w.moveTo(x, y); else w.lineTo(x, y);
            }
            stroke(g, w, 0.2f, c(accent, 0xE0).getRGB());
        }
        disc(g, 5, 7.2f, 2.0f, dark(ink, 0.62f) | 0xFF000000);
        radial(g, 5, 7.2f, 1.75f, accent | 0xFF000000, ink | 0xFF000000);
        ring(g, 5, 7.2f, 1.2f, 0.06f, c(dark(ink, 0.6f), 0xA0).getRGB());
        ring(g, 5, 7.2f, 4.45f, 0.1f, ink | 0xFF000000);
        ring(g, 5, 7.2f, 4.22f, 0.04f, c(accent, 0xB0).getRGB());
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            disc(g, 5 + (float) Math.cos(a) * 4.45f, 7.2f + (float) Math.sin(a) * 4.45f, i % 3 == 0 ? 0.13f : 0.07f, accent | 0xFF000000);
        }
        for (int s = -1; s <= 1; s += 2) {          // laurels under the sun
            for (int i = 0; i < 6; i++) {
                float x = 5 + s * (0.55f + i * 0.55f), y = 14.3f - i * i * 0.055f;
                fill(g, leaf(x, y - 0.22f, 0.75f, 0.26f, s * (0.5 + i * 0.08) + (s < 0 ? Math.PI : 0) - 0.5 * s), ink | 0xFF000000);
                fill(g, leaf(x, y + 0.24f, 0.7f, 0.24f, s * 0.6 + (s < 0 ? Math.PI : 0)), c(ink, 0xC0).getRGB());
            }
        }
        disc(g, 5, 14.35f, 0.2f, accent | 0xFF000000);
    }

    private static void dawn(Graphics2D g, int ink, int accent, int bottom) {
        glow(g, 5, 10.5f, 7, 0xFFF4C8, 0xA0);
        sunRays(g, 5, 10.5f, 3.4f, 6.6f, 14, 0.07f, c(ink, 0x90).getRGB(), -Math.PI / 2 + 0.11);
        g.setClip(new Rectangle2D.Float(0, 0, 10, 10.5f));
        radial(g, 5, 10.5f, 3, 0xFFFFFFFF, ink | 0xFF000000);
        g.setClip(new Rectangle2D.Float(-0.02f, -0.02f, 10.04f, 16.04f));
        // hills
        GeneralPath h1 = new GeneralPath();
        h1.moveTo(0, 11); h1.curveTo(2, 9.6, 4, 10.2, 5.5, 10.8); h1.curveTo(7, 11.4, 8.6, 9.8, 10, 10.4); h1.lineTo(10, 16); h1.lineTo(0, 16); h1.closePath();
        g.setPaint(new java.awt.GradientPaint(0, 10, c(dark(bottom, 0.85f)), 0, 16, c(dark(bottom, 0.55f))));
        g.fill(h1);
        GeneralPath h2 = new GeneralPath();
        h2.moveTo(0, 13); h2.curveTo(3, 11.4, 6, 13.6, 10, 12.2); h2.lineTo(10, 16); h2.lineTo(0, 16); h2.closePath();
        fill(g, h2, dark(bottom, 0.45f));
        for (int i = 0; i < 3; i++) line(g, 1.5f + i * 2.8f, 3.2f + i * 0.6f, 2.4f + i * 2.8f, 2.9f + i * 0.6f, 0.08f, c(accent, 0x90).getRGB());
    }

    private static void dusk(Graphics2D g, int ink, int top) {
        stars(g, 40, 0xE0FFFFFF, 2);
        glow(g, 5.2f, 5.5f, 4.2f, ink, 0x60);
        disc(g, 5.2f, 5.5f, 2.3f, ink | 0xFF000000);
        disc(g, 6.2f, 4.8f, 2.05f, top | 0xFF000000);
        g.setPaint(c(top));
        // drifting clouds
        for (int i = 0; i < 3; i++) {
            float y = 10.5f + i * 1.7f, x = 1 + i * 2.6f;
            fill(g, new Ellipse2D.Float(x, y, 3.2f, 0.9f), 0x30FFFFFF);
            fill(g, new Ellipse2D.Float(x + 0.8f, y - 0.4f, 1.6f, 0.9f), 0x30FFFFFF);
        }
    }

    private static void horizon(Graphics2D g, int ink, int bottom) {
        glow(g, 5, 9.5f, 6, 0xFFE8C8, 0x90);
        g.setClip(new Rectangle2D.Float(0, 0, 10, 9.5f));
        radial(g, 5, 9.5f, 2.6f, 0xFFFFFFFF, ink | 0xFF000000);
        g.setClip(new Rectangle2D.Float(-0.02f, -0.02f, 10.04f, 16.04f));
        vGrad(g, 0, 9.5f, 10, 6.5f, dark(bottom, 0.75f), dark(bottom, 0.4f));
        for (int i = 0; i < 9; i++) {
            float y = 10 + i * 0.62f, half = 2.4f - i * 0.22f;
            line(g, 5 - half, y, 5 + half, y, 0.12f, c(ink, 0xB0 - i * 14).getRGB());
        }
        line(g, 0, 9.5f, 10, 9.5f, 0.06f, 0xC0FFFFFF);
    }

    private static void blossom(Graphics2D g, int ink, int bottom) {
        GeneralPath br = new GeneralPath();
        br.moveTo(-0.5, 2.2); br.curveTo(2.5, 3.2, 4.5, 2.0, 6.5, 4.2); br.curveTo(7.8, 5.6, 9.2, 5.2, 10.5, 6.4);
        stroke(g, br, 0.38f, 0xFF5A2A30);
        GeneralPath tw = new GeneralPath();
        tw.moveTo(3.4, 2.6); tw.curveTo(3.8, 1.4, 4.8, 0.8, 5.4, 0.4);
        stroke(g, tw, 0.18f, 0xFF5A2A30);
        float[][] fl = {{1.2f, 2.5f, 0.9f}, {3.0f, 3.1f, 1.1f}, {5.0f, 1.0f, 0.8f}, {6.2f, 4.0f, 1.2f}, {8.4f, 5.4f, 1.0f}, {4.4f, 2.8f, 0.7f}, {9.6f, 6.2f, 0.7f}};
        for (int i = 0; i < fl.length; i++) {
            flower(g, fl[i][0], fl[i][1], fl[i][2], c(i % 2 == 0 ? 0xFFFFFFFF : ink, 0xF0).getRGB(), 0xFFE86A9A, i * 0.7);
            disc(g, fl[i][0], fl[i][1], fl[i][2] * 0.12f, 0xFFFFD27A);
        }
        for (int i = 0; i < 16; i++) {
            float x = rnd(i, 3) * 10, y = 6 + rnd(i, 4) * 10;
            fill(g, leaf(x, y, 0.55f, 0.32f, rnd(i, 5) * 6), c(i % 3 == 0 ? 0xFFFFFF : ink, 0xC0).getRGB());
        }
    }

    private static void solstice(Graphics2D g, int ink, int accent) {
        glow(g, 5, 6.5f, 5, ink, 0x70);
        sunRays(g, 5, 6.5f, 2.3f, 4.4f, 12, 0.12f, ink | 0xFF000000, 0);
        sunRays(g, 5, 6.5f, 2.3f, 3.4f, 12, 0.08f, c(accent, 0xC0).getRGB(), Math.PI / 12);
        ring(g, 5, 6.5f, 2.0f, 0.16f, ink | 0xFF000000);
        radial(g, 5, 6.5f, 1.4f, accent | 0xFF000000, ink | 0xFF000000);
        line(g, 1, 12.6f, 9, 12.6f, 0.08f, ink | 0xFF000000);
        line(g, 2.2f, 13.3f, 7.8f, 13.3f, 0.05f, c(ink, 0xA0).getRGB());
        for (int i = 0; i < 3; i++) disc(g, 3.5f + i * 1.5f, 14.3f, 0.14f, ink | 0xFF000000);
    }

    private static void eclipse(Graphics2D g, int ink, int accent, int top) {
        stars(g, 30, 0xA0FFFFFF, 6);
        glow(g, 5, 7, 5.5f, ink, 0xB0);
        for (int i = 0; i < 18; i++) {           // corona streaks
            double a = Math.PI * 2 * i / 18 + rnd(i, 7) * 0.2;
            float l = 3.2f + rnd(i, 8) * 1.8f;
            line(g, 5 + (float) Math.cos(a) * 2.6f, 7 + (float) Math.sin(a) * 2.6f, 5 + (float) Math.cos(a) * l, 7 + (float) Math.sin(a) * l, 0.07f, c(accent, 0x90).getRGB());
        }
        ring(g, 5, 7, 2.55f, 0.28f, accent | 0xFF000000);
        disc(g, 5, 7, 2.42f, 0xFF050408);
        glow(g, 6.4f, 5.6f, 0.9f, 0xFFFFFF, 0xFF);
    }

    private static void ember(Graphics2D g, int ink, int accent) {
        GeneralPath coal = new GeneralPath();
        coal.moveTo(0, 9); coal.curveTo(2, 8.3, 4, 9.4, 6, 8.8); coal.curveTo(8, 8.2, 9, 9.2, 10, 8.6); coal.lineTo(10, 16); coal.lineTo(0, 16); coal.closePath();
        fill(g, coal, 0xFF1A0806);
        g.setClip(coal);
        for (int i = 0; i < 28; i++) {
            float x = rnd(i, 11) * 10, y = 9 + rnd(i, 12) * 7;
            GeneralPath crack = new GeneralPath();
            crack.moveTo(x, y);
            for (int j = 0; j < 4; j++) { x += (rnd(i * 5 + j, 13) - 0.5f) * 1.6f; y += (rnd(i * 5 + j, 14) - 0.4f) * 1.1f; crack.lineTo(x, y); }
            stroke(g, crack, 0.16f, c(accent, 0xD0).getRGB());
            stroke(g, crack, 0.06f, ink | 0xFF000000);
        }
        g.setClip(new Rectangle2D.Float(-0.02f, -0.02f, 10.04f, 16.04f));
        for (int i = 0; i < 24; i++) {
            float x = rnd(i, 15) * 10, y = rnd(i, 16) * 9;
            glow(g, x, y, 0.35f, ink, 0xFF);
            disc(g, x, y, 0.06f, 0xFFFFFFFF);
        }
    }

    private static void tide(Graphics2D g, int ink, int bottom) {
        glow(g, 5, 8, 5, 0xFFF0D8, 0x90);
        g.setClip(new Rectangle2D.Float(0, 0, 10, 8));
        radial(g, 5, 8, 2.2f, 0xFFFFFFFF, ink | 0xFF000000);
        g.setClip(new Rectangle2D.Float(-0.02f, -0.02f, 10.04f, 16.04f));
        for (int r = 0; r < 7; r++) {
            float y = 8 + r * 1.2f;
            GeneralPath w = new GeneralPath();
            w.moveTo(0, y);
            for (float x = 0; x <= 10.01f; x += 0.25f) w.lineTo(x, y + Math.sin(x * 1.6 + r * 1.3) * 0.28);
            w.lineTo(10, 16.1); w.lineTo(0, 16.1); w.closePath();
            fill(g, w, Paint.mix(0x5FD0E8, bottom, r / 6f) | 0xD0000000);
            GeneralPath crest = new GeneralPath();
            crest.moveTo(0, y);
            for (float x = 0; x <= 10.01f; x += 0.25f) crest.lineTo(x, y + Math.sin(x * 1.6 + r * 1.3) * 0.28);
            stroke(g, crest, 0.06f, 0x90FFFFFF);
        }
    }

    private static void aurora(Graphics2D g, int ink, int accent) {
        stars(g, 60, 0xD0FFFFFF, 9);
        for (int band = 0; band < 3; band++) {
            int col = band == 1 ? accent : ink;
            for (float x = -1; x < 11; x += 0.08f) {
                float y0 = 2 + band * 1.6f + (float) Math.sin(x * 0.9 + band) * 1.2f;
                float len = 3.5f + (float) Math.sin(x * 2.3 + band * 2) * 1.2f;
                g.setPaint(new java.awt.GradientPaint(0, y0, c(col, 0), 0, y0 + len * 0.3f, c(col, 0x30)));
                g.fill(new Rectangle2D.Float(x, y0, 0.09f, len * 0.3f));
                g.setPaint(new java.awt.GradientPaint(0, y0 + len * 0.3f, c(col, 0x30), 0, y0 + len, c(col, 0)));
                g.fill(new Rectangle2D.Float(x, y0 + len * 0.3f, 0.09f, len * 0.7f));
            }
        }
        GeneralPath m = new GeneralPath();
        m.moveTo(0, 13); m.lineTo(2.2, 10.4); m.lineTo(3.6, 12); m.lineTo(5.6, 9.4); m.lineTo(7.6, 12.2); m.lineTo(8.8, 11); m.lineTo(10, 12.4); m.lineTo(10, 16); m.lineTo(0, 16); m.closePath();
        fill(g, m, 0xFF0A1622);
        GeneralPath snow = new GeneralPath();
        snow.moveTo(4.9, 10.4); snow.lineTo(5.6, 9.4); snow.lineTo(6.3, 10.4); snow.lineTo(5.9, 10.2); snow.lineTo(5.6, 10.6); snow.lineTo(5.3, 10.2); snow.closePath();
        fill(g, snow, 0xFFDDEEFF);
        GeneralPath snow2 = new GeneralPath();
        snow2.moveTo(1.7, 11); snow2.lineTo(2.2, 10.4); snow2.lineTo(2.7, 11); snow2.lineTo(2.2, 10.85); snow2.closePath();
        fill(g, snow2, 0xFFDDEEFF);
    }

    private static void phoenix(Graphics2D g, int ink, int accent) {
        glow(g, 5, 7, 5.5f, ink, 0x90);
        for (int side = -1; side <= 1; side += 2) {
            for (int f = 0; f < 6; f++) {
                GeneralPath wing = new GeneralPath();
                float sx = 5 + side * 0.6f, sy = 6.2f;
                float tx = 5 + side * (2.2f + f * 0.55f), ty = 2.4f + f * 0.9f;
                wing.moveTo(sx, sy);
                wing.quadTo(5 + side * (1.6f + f * 0.4f), 3 + f * 0.3f, tx, ty);
                wing.quadTo(5 + side * (1.8f + f * 0.35f), 5.4f + f * 0.4f, sx, sy + 0.6f);
                wing.closePath();
                g.setPaint(new java.awt.GradientPaint(sx, sy, c(accent), tx, ty, c(Paint.mix(ink, 0xC8200A, f / 6f))));
                g.fill(wing);
            }
        }
        GeneralPath body = new GeneralPath();
        body.moveTo(5, 4.2); body.quadTo(5.9, 6, 5.3, 8.4); body.lineTo(4.7, 8.4); body.quadTo(4.1, 6, 5, 4.2); body.closePath();
        fill(g, body, accent | 0xFF000000);
        disc(g, 5, 4.4f, 0.45f, accent | 0xFF000000);
        fill(g, new GeneralPath(new java.awt.geom.Path2D.Float() {{ moveTo(5.4f, 4.3f); lineTo(6.0f, 4.5f); lineTo(5.4f, 4.6f); closePath(); }}), ink | 0xFF000000);
        for (int t = 0; t < 5; t++) {
            GeneralPath tail = new GeneralPath();
            tail.moveTo(5, 8.2);
            float ex = 5 + (t - 2) * 1.1f, ey = 14.5f - Math.abs(t - 2) * 0.7f;
            tail.curveTo(5 + (t - 2) * 0.2f, 10, ex - (t - 2) * 0.6f, 12, ex, ey);
            stroke(g, tail, 0.32f, c(Paint.mix(accent, ink, t / 4f), 0xE0).getRGB());
            glow(g, ex, ey, 0.6f, ink, 0xC0);
        }
    }

    private static void glacier(Graphics2D g, int ink, int accent) {
        for (int i = 0; i < 9; i++) {
            float x = rnd(i, 21) * 10, y = rnd(i, 22) * 16;
            GeneralPath shard = new GeneralPath();
            shard.moveTo(x, y);
            shard.lineTo(x + 1.6f + rnd(i, 23) * 1.4f, y + 0.6f);
            shard.lineTo(x + 0.6f, y + 2 + rnd(i, 24) * 1.6f);
            shard.closePath();
            fill(g, shard, c(i % 2 == 0 ? ink : accent, 0x40).getRGB());
        }
        for (int i = 0; i < 12; i++) {
            float x = rnd(i, 25) * 10, y = rnd(i, 26) * 16;
            GeneralPath crack = new GeneralPath();
            crack.moveTo(x, y);
            for (int j = 0; j < 5; j++) { x += (rnd(i * 7 + j, 27) - 0.5f) * 2.2f; y += (rnd(i * 7 + j, 28) - 0.3f) * 1.8f; crack.lineTo(x, y); }
            stroke(g, crack, 0.09f, c(accent, 0x90).getRGB());
            stroke(g, crack, 0.03f, 0xE0FFFFFF);
        }
        for (int i = 0; i < 10; i++) glow(g, rnd(i, 29) * 10, rnd(i, 30) * 16, 0.5f, 0xFFFFFF, 0xC0);
    }

    private static void verdant(Graphics2D g, int ink, int accent, int top) {
        for (int i = 0; i < 46; i++) {
            float x = rnd(i, 31) * 11 - 0.5f, y = rnd(i, 32) * 17 - 0.5f;
            double a = rnd(i, 33) * Math.PI * 2;
            float l = 2.2f + rnd(i, 34) * 1.6f;
            int col = Paint.mix(top, ink, rnd(i, 35)) | 0xF0000000;
            fill(g, leaf(x, y, l, l * 0.42f, a), col);
            float cx = (float) Math.cos(a) * l * 0.45f, cy = (float) Math.sin(a) * l * 0.45f;
            line(g, x - cx, y - cy, x + cx, y + cy, 0.05f, c(accent, 0x90).getRGB());
        }
        for (int i = 0; i < 6; i++) glow(g, rnd(i, 36) * 10, rnd(i, 37) * 16, 1.2f, accent, 0x30);
    }

    private static void koi(Graphics2D g, int ink, int accent) {
        for (int i = 0; i < 5; i++) ring(g, 5, 8, 1.5f + i * 1.1f, 0.04f, 0x18FFFFFF);
        float[][] pads = {{1.5f, 2.2f, 1.3f}, {8.2f, 3.4f, 1.0f}, {2.2f, 13.2f, 1.4f}, {8.4f, 12.6f, 1.1f}};
        for (float[] p : pads) {
            g.setPaint(c(0x2A8A4A));
            g.fill(new java.awt.geom.Arc2D.Float(p[0] - p[2], p[1] - p[2], p[2] * 2, p[2] * 2, 20, 320, java.awt.geom.Arc2D.PIE));
            line(g, p[0], p[1], p[0] + p[2] * 0.8f, p[1] - p[2] * 0.3f, 0.04f, 0x502A5A3A);
        }
        flower(g, 8.4f, 12.6f, 0.6f, 0xFFFFB0D0, 0xFFFFD27A, 0.3);
        for (int f = 0; f < 2; f++) {
            double a = f * Math.PI + 0.6;
            float cx = 5 + (float) Math.cos(a) * 2.4f, cy = 8 + (float) Math.sin(a) * 3.2f;
            java.awt.geom.AffineTransform save = g.getTransform();
            g.translate(cx, cy);
            g.rotate(a + Math.PI / 2);
            int body = f == 0 ? ink : 0xFFFFFFFF, spot = f == 0 ? 0xFFFFFFFF : ink;
            GeneralPath tail = new GeneralPath();
            tail.moveTo(-1.3, 0); tail.lineTo(-2.3, -0.7); tail.quadTo(-2.0, 0, -2.3, 0.7); tail.closePath();
            fill(g, tail, c(body, 0xD0).getRGB());
            fill(g, new Ellipse2D.Float(-1.5f, -0.55f, 3f, 1.1f), body | 0xFF000000);
            fill(g, new Ellipse2D.Float(-0.4f, -0.4f, 0.9f, 0.6f), spot | 0xFF000000);
            fill(g, leaf(0.2f, 0.7f, 0.9f, 0.35f, 0.6), c(body, 0xB0).getRGB());
            fill(g, leaf(0.2f, -0.7f, 0.9f, 0.35f, -0.6), c(body, 0xB0).getRGB());
            disc(g, 1.1f, -0.25f, 0.08f, 0xFF101010);
            disc(g, 1.1f, 0.25f, 0.08f, 0xFF101010);
            g.setTransform(save);
        }
    }

    private static void thunder(Graphics2D g, int ink, int accent, int top) {
        for (int i = 0; i < 26; i++) {
            float x = rnd(i, 41) * 12 - 1, y = rnd(i, 42) * 5.5f - 0.5f, r = 1 + rnd(i, 43) * 1.4f;
            radial(g, x, y, r, Paint.mix(top, 0xFFFFFF, 0.25f) | 0xFF000000, c(top, 0).getRGB());
        }
        GeneralPath bolt = new GeneralPath();
        bolt.moveTo(5.6, 3.2); bolt.lineTo(3.8, 8.0); bolt.lineTo(5.2, 8.0); bolt.lineTo(3.6, 14.2); bolt.lineTo(7.0, 6.8); bolt.lineTo(5.4, 6.8); bolt.lineTo(6.8, 3.2); bolt.closePath();
        glow(g, 5.2f, 8.6f, 5, ink, 0x80);
        stroke(g, bolt, 0.4f, c(accent, 0x90).getRGB());
        fill(g, bolt, ink | 0xFF000000);
        fill(g, bolt, 0x60FFFFFF);
        for (int i = 0; i < 40; i++) {
            float x = rnd(i, 44) * 10, y = 5 + rnd(i, 45) * 11;
            line(g, x, y, x - 0.2f, y + 0.7f, 0.04f, 0x50BFD8FF);
        }
    }

    private static void royal(Graphics2D g, int ink, int accent, int top) {
        for (int y = -1; y < 18; y++) for (int x = -1; x < 12; x++) {           // damask diamonds
            float cx = x + (y % 2 == 0 ? 0 : 0.5f), cy = y;
            GeneralPath dm = new GeneralPath();
            dm.moveTo(cx, cy - 0.42f); dm.quadTo(cx + 0.12f, cy, cx + 0.32f, cy); dm.quadTo(cx + 0.12f, cy, cx, cy + 0.42f);
            dm.quadTo(cx - 0.12f, cy, cx - 0.32f, cy); dm.quadTo(cx - 0.12f, cy, cx, cy - 0.42f);
            fill(g, dm, c(Paint.mix(top, 0xFFFFFF, 0.15f), 0x60).getRGB());
        }
        GeneralPath shield = new GeneralPath();
        shield.moveTo(2.6, 3.2); shield.lineTo(7.4, 3.2); shield.lineTo(7.4, 7.6); shield.quadTo(7.4, 10.6, 5, 11.8); shield.quadTo(2.6, 10.6, 2.6, 7.6); shield.closePath();
        fill(g, shield, dark(top, 0.6f));
        stroke(g, shield, 0.22f, ink | 0xFF000000);
        stroke(g, shield, 0.06f, accent | 0xFF000000);
        sunRays(g, 5, 7.1f, 1.1f, 1.95f, 10, 0.14f, ink | 0xFF000000, 0);
        radial(g, 5, 7.1f, 0.95f, accent | 0xFF000000, ink | 0xFF000000);
        GeneralPath crown = new GeneralPath();
        crown.moveTo(3.6, 2.8); crown.lineTo(3.4, 1.4); crown.lineTo(4.2, 2.1); crown.lineTo(5, 1.0); crown.lineTo(5.8, 2.1); crown.lineTo(6.6, 1.4); crown.lineTo(6.4, 2.8); crown.closePath();
        fill(g, crown, ink | 0xFF000000);
        for (int i = 0; i < 3; i++) disc(g, 3.4f + i * 1.6f, i == 1 ? 1.0f : 1.4f, 0.16f, accent | 0xFF000000);
        line(g, 1.2f, 13.6f, 8.8f, 13.6f, 0.1f, ink | 0xFF000000);
        line(g, 1.2f, 14.2f, 8.8f, 14.2f, 0.04f, c(ink, 0xA0).getRGB());
    }

    /** A cut crystal high on the cape pouring a fan of colours down to the hem, with sparkles in the light. */
    private static void prism(Graphics2D g, int ink) {
        stars(g, 22, 0x60FFFFFF, 12);
        int[] rainbow = {0xFFFF4D6A, 0xFFFF9A3D, 0xFFFFE03D, 0xFF5AE08A, 0xFF3DC8FF, 0xFF6A7AFF, 0xFFC86AFF};
        float gx = 5, gy = 5.2f;
        // the light: soft wedges fanning down from the crystal's point
        for (int i = 0; i < rainbow.length; i++) {
            float x0 = -0.6f + i * (11.2f / rainbow.length), x1 = x0 + 11.2f / rainbow.length;
            GeneralPath band = new GeneralPath();
            band.moveTo(gx - 0.12f + i * 0.04f, gy + 2.4f);
            band.lineTo(x0, 16.2f); band.lineTo(x1, 16.2f);
            band.lineTo(gx - 0.08f + i * 0.04f, gy + 2.4f);
            band.closePath();
            g.setPaint(new java.awt.GradientPaint(gx, gy + 2.4f, c((rainbow[i] & 0xFFFFFF) | 0xE0000000), gx, 16.2f, c((rainbow[i] & 0xFFFFFF) | 0x50000000)));
            g.fill(band);
        }
        for (int i = 0; i < 18; i++) {
            float k = rnd(i, 71), x = 0.8f + rnd(i, 72) * 8.4f, y = gy + 4 + k * 10.5f;
            Paint.fill(g, star(x, y, 0.22f + rnd(i, 73) * 0.18f, 0.06f, 4, 0), 0xD0FFFFFF);
        }
        // the crystal: a long hexagonal cut with facets
        glow(g, gx, gy, 2.6f, 0xFFFFFF, 0x90);
        float[][] pts = {{gx, gy - 3.1f}, {gx + 1.5f, gy - 1.6f}, {gx + 1.5f, gy + 0.6f}, {gx, gy + 2.6f}, {gx - 1.5f, gy + 0.6f}, {gx - 1.5f, gy - 1.6f}};
        GeneralPath gem = new GeneralPath();
        gem.moveTo(pts[0][0], pts[0][1]);
        for (int i = 1; i < pts.length; i++) gem.lineTo(pts[i][0], pts[i][1]);
        gem.closePath();
        g.setPaint(new java.awt.GradientPaint(gx - 1.5f, gy - 3, c(0xF0FFFFFF), gx + 1.5f, gy + 2.6f, c(0xC0B8D8FF)));
        g.fill(gem);
        int facet = 0x50FFFFFF, shade = 0x307080C0;
        GeneralPath f1 = new GeneralPath();
        f1.moveTo(gx, gy - 3.1f); f1.lineTo(gx + 0.5f, gy - 0.5f); f1.lineTo(gx, gy + 2.6f); f1.lineTo(gx - 0.5f, gy - 0.5f); f1.closePath();
        Paint.fill(g, f1, facet);
        GeneralPath f2 = new GeneralPath();
        f2.moveTo(gx + 0.5f, gy - 0.5f); f2.lineTo(gx + 1.5f, gy - 1.6f); f2.lineTo(gx + 1.5f, gy + 0.6f); f2.lineTo(gx, gy + 2.6f); f2.closePath();
        Paint.fill(g, f2, shade);
        line(g, gx - 1.5f, gy - 1.6f, gx + 1.5f, gy - 1.6f, 0.05f, 0x80FFFFFF);
        stroke(g, gem, 0.08f, ink | 0xFF000000);
        Paint.fill(g, star(gx - 0.7f, gy - 1.9f, 0.5f, 0.1f, 4, 0), 0xFFFFFFFF);
    }

    private static void moonrise(Graphics2D g, int ink, int accent) {
        stars(g, 45, 0xC0FFFFFF, 14);
        glow(g, 5, 7, 4.6f, ink, 0x70);
        radial(g, 5, 7, 2.6f, ink | 0xFF000000, Paint.mix(ink, 0xC8C0A8, 0.4f) | 0xFF000000);
        float[][] cr = {{4.2f, 6.2f, 0.45f}, {5.9f, 7.6f, 0.6f}, {5.4f, 5.6f, 0.25f}, {4.3f, 8.1f, 0.3f}};
        for (float[] k : cr) { disc(g, k[0], k[1], k[2], 0x30605040); ring(g, k[0], k[1], k[2], 0.04f, 0x40FFFFFF); }
        for (int i = 0; i < 14; i++) {
            float x = i * 0.78f - 0.4f + rnd(i, 51) * 0.3f, hgt = 2.6f + rnd(i, 52) * 2.6f, base = 16.2f;
            GeneralPath pine = new GeneralPath();
            pine.moveTo(x, base - hgt);
            for (int t = 0; t < 4; t++) {
                float y = base - hgt + hgt * (t + 1) / 4.6f, wd = 0.25f + t * 0.18f;
                pine.lineTo(x + wd, y); pine.lineTo(x + wd * 0.45f, y);
            }
            pine.lineTo(x + 0.12f, base); pine.lineTo(x - 0.12f, base);
            for (int t = 3; t >= 0; t--) {
                float y = base - hgt + hgt * (t + 1) / 4.6f, wd = 0.25f + t * 0.18f;
                pine.lineTo(x - wd * 0.45f, y); pine.lineTo(x - wd, y);
            }
            pine.closePath();
            fill(g, pine, accent | 0xFF000000);
        }
    }

    private static void constellation(Graphics2D g, int ink, int accent) {
        stars(g, 80, 0x90FFFFFF, 15);
        float[][][] sets = {
                {{1.4f, 2.0f}, {2.6f, 2.8f}, {3.4f, 2.2f}, {4.6f, 3.0f}, {4.2f, 4.4f}, {2.8f, 4.6f}},
                {{6.2f, 6.0f}, {7.0f, 7.2f}, {8.4f, 7.0f}, {7.6f, 8.6f}, {8.8f, 9.6f}},
                {{1.8f, 10.0f}, {3.0f, 11.4f}, {2.2f, 12.6f}, {3.8f, 13.4f}, {5.0f, 12.4f}},
                {{6.4f, 12.6f}, {7.8f, 13.8f}, {8.6f, 12.4f}}};
        for (float[][] s : sets) {
            for (int i = 0; i < s.length - 1; i++) line(g, s[i][0], s[i][1], s[i + 1][0], s[i + 1][1], 0.04f, c(accent, 0xA0).getRGB());
            for (float[] p : s) { glow(g, p[0], p[1], 0.5f, ink, 0xD0); disc(g, p[0], p[1], 0.1f, 0xFFFFFFFF); }
        }
        ring(g, 5, 8, 4.4f, 0.03f, c(accent, 0x40).getRGB());
    }

    private static void mirage(Graphics2D g, int ink, int accent) {
        glow(g, 5, 5.2f, 4.4f, 0xFFFFFF, 0x80);
        radial(g, 5, 5.2f, 2.3f, 0xFFFFFFFF, ink | 0xFF000000);
        for (int i = 0; i < 4; i++) {
            float y = 7 + i * 0.5f;
            GeneralPath wv = new GeneralPath();
            wv.moveTo(2, y);
            for (float x = 2; x <= 8; x += 0.2f) wv.lineTo(x, y + Math.sin(x * 4 + i) * 0.06);
            stroke(g, wv, 0.04f, 0x50FFFFFF);
        }
        int[] dunes = {0xFFE8B070, 0xFFD08A4A, 0xFFB06A34, 0xFF8A4A2A};
        for (int d = 0; d < 4; d++) {
            GeneralPath du = new GeneralPath();
            float y = 9 + d * 1.6f;
            du.moveTo(-0.5, y + 1);
            du.curveTo(2 + d, y - 1.2, 5 - d * 0.5, y + 1.2, 10.5, y - 0.2f + (d % 2) * 0.8f);
            du.lineTo(10.5, 16.5); du.lineTo(-0.5, 16.5); du.closePath();
            fill(g, du, dunes[d]);
            GeneralPath ridge = new GeneralPath();
            ridge.moveTo(-0.5, y + 1);
            ridge.curveTo(2 + d, y - 1.2, 5 - d * 0.5, y + 1.2, 10.5, y - 0.2f + (d % 2) * 0.8f);
            stroke(g, ridge, 0.05f, 0x60FFF0D0);
        }
    }

    private static void coral(Graphics2D g, int ink, int accent) {
        for (int i = 0; i < 6; i++) {
            GeneralPath ray = new GeneralPath();
            float x = 1 + i * 1.7f;
            ray.moveTo(x, -0.2); ray.lineTo(x + 0.7f, -0.2); ray.lineTo(x + 2.4f, 12); ray.lineTo(x + 1.0f, 12); ray.closePath();
            g.setPaint(new java.awt.GradientPaint(0, 0, c(0x30FFFFFF), 0, 12, c(0x00FFFFFF)));
            g.fill(ray);
        }
        vGrad(g, 0, 13.4f, 10, 2.6f, 0xFFE8C890, 0xFFC8A060);
        branch(g, 2.4f, 14, -Math.PI / 2, 2.6f, 0.36f, 5, ink);
        branch(g, 6.6f, 14.2f, -Math.PI / 2 - 0.2, 3.0f, 0.4f, 5, Paint.mix(ink, 0xFFB43D, 0.5f));
        branch(g, 8.8f, 14, -Math.PI / 2 + 0.3, 1.8f, 0.3f, 4, accent);
        for (int i = 0; i < 7; i++) {
            float x = 1 + rnd(i, 61) * 8, y = 2 + rnd(i, 62) * 7;
            fill(g, new Ellipse2D.Float(x, y, 0.7f, 0.32f), 0xFFFFD27A);
            GeneralPath t = new GeneralPath();
            t.moveTo(x, y + 0.16f); t.lineTo(x - 0.3f, y - 0.05f); t.lineTo(x - 0.3f, y + 0.37f); t.closePath();
            fill(g, t, 0xFFFFD27A);
        }
        for (int i = 0; i < 14; i++) ring(g, rnd(i, 63) * 10, rnd(i, 64) * 12, 0.08f + rnd(i, 65) * 0.12f, 0.03f, 0x80FFFFFF);
    }

    private static void branch(Graphics2D g, float x, float y, double a, float len, float wid, int depth, int col) {
        if (depth == 0 || len < 0.2f) { disc(g, x, y, wid * 0.9f, col | 0xFF000000); return; }
        float ex = x + (float) Math.cos(a) * len, ey = y + (float) Math.sin(a) * len;
        line(g, x, y, ex, ey, wid, col | 0xFF000000);
        branch(g, ex, ey, a - 0.45, len * 0.68f, wid * 0.75f, depth - 1, col);
        branch(g, ex, ey, a + 0.5, len * 0.62f, wid * 0.75f, depth - 1, col);
    }

    /** Scattered stars over the whole design. */
    static void stars(Graphics2D g, int n, int col, int seed) {
        for (int i = 0; i < n; i++) {
            float x = rnd(i, seed * 3 + 100) * 10, y = rnd(i, seed * 3 + 101) * 16, s = 0.03f + rnd(i, seed * 3 + 102) * 0.07f;
            disc(g, x, y, s, col);
            if (s > 0.08f) { glow(g, x, y, s * 6, col & 0xFFFFFF, 0x80); line(g, x - s * 3, y, x + s * 3, y, 0.02f, col); line(g, x, y - s * 3, x, y + s * 3, 0.02f, col); }
        }
    }

    // ---- pixel passes

    private static void nebula(int[] px, int w, int h, float unit) {
        int x0 = (int) unit, y0 = (int) unit, x1 = (int) (11 * unit), y1 = (int) (17 * unit);
        for (int y = y0; y < y1 && y < h; y++) {
            for (int x = x0; x < x1 && x < w; x++) {
                float u = (x - x0) / unit, v = (y - y0) / unit;
                float n = Paint.fbm(u * 0.45f, v * 0.45f, 6, 77), m = Paint.fbm(u * 0.6f + 9, v * 0.6f, 5, 78);
                float cloud = Math.max(0, n - 0.38f) * 2.4f;
                int col = Paint.mix(0xFF4AB0, 0x4AE0FF, m);
                int c = px[y * w + x];
                px[y * w + x] = Mesh.lerp(c, col | 0xFF000000, Math.min(0.85f, cloud * cloud));
            }
        }
    }

    private static void magma(int[] px, int w, int h, float unit) {
        int x0 = (int) unit, y0 = (int) unit, x1 = (int) (11 * unit), y1 = (int) (17 * unit);
        for (int y = y0; y < y1 && y < h; y++) {
            for (int x = x0; x < x1 && x < w; x++) {
                float u = (x - x0) / unit, v = (y - y0) / unit;
                float n = Paint.fbm(u * 0.55f, v * 0.55f, 6, 91);
                float vein = 1 - Math.min(1, Math.abs(n - 0.5f) * 14);
                float rock = 0.7f + Paint.fbm(u * 3, v * 3, 3, 92) * 0.6f;
                int c = Paint.scaleRgb(0xFF16100E, rock);
                int hot = vein > 0.65f ? Paint.mix(0xFF8A2A, 0xFFE07A, (vein - 0.65f) / 0.35f) : Paint.mix(0x16100E, 0xC82A0A, vein / 0.65f);
                px[y * w + x] = Mesh.lerp(c, hot | 0xFF000000, Math.min(1, vein * 1.2f)) | 0xFF000000;
            }
        }
    }
}
