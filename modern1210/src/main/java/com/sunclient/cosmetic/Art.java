package com.sunclient.cosmetic;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Rectangle2D;

import static com.sunclient.cosmetic.Paint.*;

/**
 * The shared cosmetic textures: a material sheet (4 x 4 tiles of surfaces, mostly white so a vertex colour tints
 * them), the sprite sheet for auras and glows, and the wing, bandana and scarf patterns. All 4096 px wide.
 */
public final class Art {
    private Art() {}

    // ------------------------------------------------------------------ materials (4 x 4 tiles, 1024 px each)

    public static final int M_METAL = 0, M_LEATHER = 1, M_FABRIC = 2, M_RUBBER = 3, M_PLASTIC = 4, M_CARBON = 5, M_WOOD = 6, M_MESH = 7,
            M_SUEDE = 8, M_GLITTER = 9, M_KNIT = 10, M_PLAIN = 11, M_GOLD = 12, M_CUSHION = 13, M_NEON = 14, M_LENS = 15;

    public static void bindMaterials() { HiTex.bind("materials", 4096, 4096, MATERIALS); }

    private static final HiTex.Painter MATERIALS = new HiTex.Painter() {
        public void paint(Graphics2D g, int w, int h) {
            float t = w / 4f;
            for (int i = 0; i < 16; i++) {
                Graphics2D d = (Graphics2D) g.create();
                d.translate((i % 4) * t, (i / 4) * t);
                d.clip(new Rectangle2D.Float(0, 0, t, t));
                d.scale(t / 100f, t / 100f);
                material(d, i);
                d.dispose();
            }
        }

        public void post(int[] px, int w, int h) {
            int t = w / 4;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int tile = (y / t) * 4 + x / t;
                    float u = (x % t) / (float) t * 100, v = (y % t) / (float) t * 100;
                    int c = px[y * w + x];
                    float k;
                    switch (tile) {
                        case M_METAL: case M_GOLD: k = 0.9f + fbm(u * 0.3f, v * 18, 3, 1) * 0.2f; break;
                        case M_LEATHER: k = 0.86f + fbm(u * 1.6f, v * 1.6f, 4, 2) * 0.22f - (noise(u * 0.25f, v * 0.25f, 3) > 0.72f ? 0.06f : 0); break;
                        case M_FABRIC: case M_SUEDE: k = 0.92f + fbm(u * 3f, v * 3f, 3, 4) * 0.14f; break;
                        case M_RUBBER: k = 0.94f + noise(u * 6, v * 6, 5) * 0.08f; break;
                        case M_WOOD: {
                            float r = (float) Math.sin((v + fbm(u * 0.05f, v * 0.2f, 3, 6) * 14) * 0.9f);
                            k = 0.78f + 0.12f * r + fbm(u * 0.6f, v * 4, 3, 7) * 0.12f;
                            break;
                        }
                        case M_GLITTER: k = 0.85f + (hashPx(x, y) > 0.985f ? 0.6f : 0) + noise(u * 2, v * 2, 8) * 0.1f; break;
                        default: k = 1; break;
                    }
                    if (k != 1) px[y * w + x] = scaleRgb(c, k);
                }
            }
        }
    };

    private static float hashPx(int x, int y) { return rnd(x * 7919 + y, 31); }

    private static void material(Graphics2D g, int i) {
        switch (i) {
            case M_METAL: vGrad(g, 0, 0, 100, 100, 0xFFE8EAEE, 0xFFC4C8D0); break;
            case M_GOLD: vGrad(g, 0, 0, 100, 100, 0xFFFFFFFF, 0xFFE0E0E0); break;
            case M_LEATHER: case M_SUEDE: vGrad(g, 0, 0, 100, 100, 0xFFF2F2F2, 0xFFE0E0E0); break;
            case M_FABRIC:
                vGrad(g, 0, 0, 100, 100, 0xFFF4F4F4, 0xFFE8E8E8);
                for (int k = 0; k < 100; k++) { line(g, k + 0.5f, 0, k + 0.5f, 100, 0.25f, 0x14000000); line(g, 0, k + 0.5f, 100, k + 0.5f, 0.25f, 0x10000000); }
                break;
            case M_RUBBER: vGrad(g, 0, 0, 100, 100, 0xFFEAEAEA, 0xFFDDDDDD); break;
            case M_PLASTIC:
                vGrad(g, 0, 0, 100, 100, 0xFFFFFFFF, 0xFFE6E6E6);
                g.setPaint(new GradientPaint(0, 18, c(0x00FFFFFF), 0, 30, c(0x60FFFFFF)));
                g.fill(new Rectangle2D.Float(0, 18, 100, 12));
                break;
            case M_CARBON:
                vGrad(g, 0, 0, 100, 100, 0xFF8A8C92, 0xFF6A6C72);
                for (int y = 0; y < 100; y += 4) for (int x = 0; x < 100; x += 4) {
                    boolean a = ((x + y) / 4) % 2 == 0;
                    g.setPaint(new GradientPaint(x, y, c(a ? 0xFFB0B2B8 : 0xFF5A5C62), x + 4, y + 4, c(a ? 0xFF7A7C82 : 0xFF8A8C92)));
                    g.fill(new Rectangle2D.Float(x, y, 4, 4));
                }
                break;
            case M_WOOD: vGrad(g, 0, 0, 100, 100, 0xFFFFFFFF, 0xFFEAEAEA); break;
            case M_MESH:
                vGrad(g, 0, 0, 100, 100, 0xFFF4F4F4, 0xFFE4E4E4);
                for (int y = 0; y < 100; y += 3) for (int x = 0; x < 100; x += 3) disc(g, x + 1.5f + (y / 3 % 2) * 1.5f, y + 1.5f, 0.75f, 0x40000000);
                break;
            case M_GLITTER: vGrad(g, 0, 0, 100, 100, 0xFFF0F0F0, 0xFFD8D8D8); break;
            case M_KNIT:
                vGrad(g, 0, 0, 100, 100, 0xFFF4F4F4, 0xFFE4E4E4);
                for (int y = 0; y < 100; y += 5) for (int x = 0; x < 100; x += 5) {
                    fill(g, leaf(x + 1.3f, y + 2.5f, 4.4f, 1.6f, 1.15), 0x30000000);
                    fill(g, leaf(x + 3.7f, y + 2.5f, 4.4f, 1.6f, -1.15), 0x30000000);
                    fill(g, leaf(x + 1.3f, y + 2.2f, 3.6f, 1.1f, 1.15), 0x40FFFFFF);
                    fill(g, leaf(x + 3.7f, y + 2.2f, 3.6f, 1.1f, -1.15), 0x40FFFFFF);
                }
                break;
            case M_CUSHION:
                radial(g, 50, 50, 72, 0xFFFFFFFF, 0xFFC8C8C8);
                for (int k = 0; k < 24; k++) {
                    double a = Math.PI * 2 * k / 24;
                    line(g, 50 + (float) Math.cos(a) * 14, 50 + (float) Math.sin(a) * 14, 50 + (float) Math.cos(a) * 49, 50 + (float) Math.sin(a) * 49, 0.8f, 0x22000000);
                }
                ring(g, 50, 50, 46, 1.4f, 0x30000000);
                break;
            case M_NEON:
                vGrad(g, 0, 0, 100, 50, 0xFF606060, 0xFFFFFFFF);
                vGrad(g, 0, 50, 100, 50, 0xFFFFFFFF, 0xFF606060);
                break;
            case M_LENS:
                vGrad(g, 0, 0, 100, 100, 0xF0FFFFFF, 0xB0FFFFFF);
                g.setPaint(new GradientPaint(0, 0, c(0x70FFFFFF), 40, 40, c(0x00FFFFFF)));
                GeneralPath glint = new GeneralPath();
                glint.moveTo(8, 0); glint.lineTo(30, 0); glint.lineTo(0, 34); glint.lineTo(0, 12); glint.closePath();
                g.fill(glint);
                break;
            default: vGrad(g, 0, 0, 100, 100, 0xFFFFFFFF, 0xFFF0F0F0); break;
        }
    }

    // ------------------------------------------------------------------ sprites (4 x 4 cells, 1024 px each)

    public static void bindSprites() { HiTex.bind("sprites", 4096, 4096, SPRITES); }

    private static final HiTex.Painter SPRITES = new HiTex.Painter() {
        public void paint(Graphics2D g, int w, int h) {
            float t = w / 4f;
            for (int i = 0; i < 16; i++) {
                Graphics2D d = (Graphics2D) g.create();
                d.translate((i % 4) * t, (i / 4) * t);
                d.clip(new Rectangle2D.Float(0, 0, t, t));
                d.scale(t / 100f, t / 100f);
                sprite(d, i);
                d.dispose();
            }
        }
    };

    private static void sprite(Graphics2D g, int i) {
        switch (i) {
            case Catalog.SP_SUN:
                glow(g, 50, 50, 48, 0xFFFFFF, 0xC0);
                for (int k = 0; k < 12; k++) {
                    double a = Math.PI * 2 * k / 12;
                    GeneralPath r = new GeneralPath();
                    r.moveTo(50 + Math.cos(a - 0.12) * 20, 50 + Math.sin(a - 0.12) * 20);
                    r.lineTo(50 + Math.cos(a) * 40, 50 + Math.sin(a) * 40);
                    r.lineTo(50 + Math.cos(a + 0.12) * 20, 50 + Math.sin(a + 0.12) * 20);
                    r.closePath();
                    fill(g, r, 0xE0FFFFFF);
                }
                radial(g, 50, 50, 19, 0xFFFFFFFF, 0xFFE8E8E8);
                break;
            case Catalog.SP_MOON:
                glow(g, 50, 50, 46, 0xFFFFFF, 0x70);
                java.awt.geom.Area moon = new java.awt.geom.Area(new Ellipse2D.Float(22, 22, 56, 56));
                moon.subtract(new java.awt.geom.Area(new Ellipse2D.Float(36, 14, 56, 56)));
                g.setPaint(new GradientPaint(20, 20, c(0xFFFFFFFF), 70, 80, c(0xFFD8D8D8)));
                g.fill(moon);
                for (int k = 0; k < 3; k++) disc(g, 32 + k * 5, 40 + k * 11, 2.5f + k, 0x18000000);
                break;
            case Catalog.SP_STAR:
                glow(g, 50, 50, 48, 0xFFFFFF, 0xB0);
                fill(g, star(50, 52, 34, 14, 5, 0), 0xFFFFFFFF);
                fill(g, star(50, 52, 20, 8, 5, 0), 0x40FFFFFF);
                line(g, 50, 4, 50, 96, 1.2f, 0x90FFFFFF);
                line(g, 4, 50, 96, 50, 1.2f, 0x90FFFFFF);
                break;
            case Catalog.SP_PETAL:
                GeneralPath pe = new GeneralPath();
                pe.moveTo(50, 90); pe.curveTo(14, 66, 18, 22, 42, 12); pe.lineTo(50, 22); pe.lineTo(58, 12); pe.curveTo(82, 22, 86, 66, 50, 90); pe.closePath();
                g.setPaint(new GradientPaint(50, 12, c(0xFFFFFFFF), 50, 90, c(0xFFE0E0E0)));
                g.fill(pe);
                line(g, 50, 86, 50, 30, 0.8f, 0x20000000);
                break;
            case Catalog.SP_SNOW:
                glow(g, 50, 50, 40, 0xFFFFFF, 0x60);
                for (int k = 0; k < 6; k++) {
                    double a = Math.PI * 2 * k / 6;
                    float ex = 50 + (float) Math.cos(a) * 38, ey = 50 + (float) Math.sin(a) * 38;
                    line(g, 50, 50, ex, ey, 4.5f, 0xFFFFFFFF);
                    for (int b = 1; b <= 2; b++) {
                        float bx = 50 + (float) Math.cos(a) * 14 * b, by = 50 + (float) Math.sin(a) * 14 * b;
                        line(g, bx, by, bx + (float) Math.cos(a + 0.8) * 10, by + (float) Math.sin(a + 0.8) * 10, 3.2f, 0xFFFFFFFF);
                        line(g, bx, by, bx + (float) Math.cos(a - 0.8) * 10, by + (float) Math.sin(a - 0.8) * 10, 3.2f, 0xFFFFFFFF);
                    }
                }
                disc(g, 50, 50, 6, 0xFFFFFFFF);
                break;
            case Catalog.SP_FLAME:
                glow(g, 50, 62, 40, 0xFFFFFF, 0x80);
                GeneralPath fl = new GeneralPath();
                fl.moveTo(50, 6); fl.curveTo(62, 30, 82, 46, 76, 70); fl.curveTo(72, 88, 28, 88, 24, 70); fl.curveTo(20, 50, 42, 38, 50, 6); fl.closePath();
                g.setPaint(new GradientPaint(50, 6, c(0x60FFFFFF), 50, 86, c(0xFFFFFFFF)));
                g.fill(fl);
                GeneralPath core = new GeneralPath();
                core.moveTo(50, 40); core.curveTo(58, 56, 66, 62, 62, 74); core.curveTo(58, 84, 42, 84, 38, 74); core.curveTo(36, 62, 46, 56, 50, 40); core.closePath();
                fill(g, core, 0xFFFFFFFF);
                break;
            case Catalog.SP_LEAF:
                g.setPaint(new GradientPaint(10, 50, c(0xFFFFFFFF), 90, 50, c(0xFFD0D0D0)));
                g.fill(leaf(50, 50, 82, 40, -0.6));
                line(g, 18, 74, 82, 26, 1.4f, 0x30000000);
                for (int k = 1; k < 5; k++) {
                    float x = 18 + k * 12.8f, y = 74 - k * 9.6f;
                    line(g, x, y, x + 3, y - 12, 0.8f, 0x20000000);
                    line(g, x, y, x + 10, y + 2, 0.8f, 0x20000000);
                }
                break;
            case Catalog.SP_BUBBLE:
                radial(g, 50, 50, 40, 0x10FFFFFF, 0x50FFFFFF);
                ring(g, 50, 50, 39, 2.4f, 0xB0FFFFFF);
                fill(g, new Ellipse2D.Float(28, 24, 18, 11), 0xD0FFFFFF);
                disc(g, 64, 70, 3.5f, 0x80FFFFFF);
                break;
            case Catalog.SP_HEART:
                glow(g, 50, 52, 46, 0xFFFFFF, 0x70);
                g.setPaint(new GradientPaint(30, 20, c(0xFFFFFFFF), 70, 90, c(0xFFD8D8D8)));
                g.fill(heart(50, 50, 34));
                fill(g, new Ellipse2D.Float(30, 30, 12, 8), 0x90FFFFFF);
                break;
            case Catalog.SP_RUNE:
                glow(g, 50, 50, 46, 0xFFFFFF, 0x80);
                ring(g, 50, 50, 32, 3, 0xFFFFFFFF);
                GeneralPath rn = new GeneralPath();
                rn.moveTo(50, 26); rn.lineTo(50, 74); rn.moveTo(36, 36); rn.lineTo(64, 58); rn.moveTo(64, 36); rn.lineTo(50, 46); rn.moveTo(38, 66); rn.lineTo(50, 58);
                stroke(g, rn, 4f, 0xFFFFFFFF);
                break;
            case Catalog.SP_SPARK:
                glow(g, 50, 50, 46, 0xFFFFFF, 0x90);
                GeneralPath bolt = new GeneralPath();
                bolt.moveTo(56, 8); bolt.lineTo(36, 52); bolt.lineTo(50, 52); bolt.lineTo(40, 92); bolt.lineTo(66, 44); bolt.lineTo(52, 44); bolt.lineTo(64, 8); bolt.closePath();
                fill(g, bolt, 0xFFFFFFFF);
                break;
            case Catalog.SP_GEM:
                glow(g, 50, 50, 46, 0xFFFFFF, 0x60);
                GeneralPath gem = new GeneralPath();
                gem.moveTo(50, 8); gem.lineTo(80, 40); gem.lineTo(50, 92); gem.lineTo(20, 40); gem.closePath();
                g.setPaint(new GradientPaint(20, 8, c(0xFFFFFFFF), 80, 92, c(0xFFB8B8B8)));
                g.fill(gem);
                GeneralPath facet = new GeneralPath();
                facet.moveTo(50, 8); facet.lineTo(62, 40); facet.lineTo(50, 92); facet.lineTo(38, 40); facet.closePath();
                fill(g, facet, 0x50FFFFFF);
                line(g, 20, 40, 80, 40, 1.2f, 0x50FFFFFF);
                break;
            case Catalog.SP_NOTE:
                glow(g, 46, 56, 40, 0xFFFFFF, 0x60);
                fill(g, new Ellipse2D.Float(24, 62, 24, 17), 0xFFFFFFFF);
                fill(g, new Ellipse2D.Float(56, 54, 24, 17), 0xFFFFFFFF);
                line(g, 46, 70, 46, 18, 5, 0xFFFFFFFF);
                line(g, 78, 62, 78, 12, 5, 0xFFFFFFFF);
                GeneralPath beam = new GeneralPath();
                beam.moveTo(44, 14); beam.lineTo(80, 6); beam.lineTo(80, 18); beam.lineTo(44, 26); beam.closePath();
                fill(g, beam, 0xFFFFFFFF);
                break;
            case Catalog.SP_BUTTERFLY:
                for (int s = -1; s <= 1; s += 2) {
                    g.setPaint(new GradientPaint(50, 50, c(0xFFFFFFFF), 50 + s * 44, 20, c(0xFFD0D0D0)));
                    g.fill(new Ellipse2D.Float(s < 0 ? 8 : 50, 12, 42, 40));
                    g.fill(new Ellipse2D.Float(s < 0 ? 18 : 50, 46, 32, 34));
                    disc(g, 50 + s * 22, 32, 5, 0x40000000);
                }
                fill(g, new Ellipse2D.Float(46, 26, 8, 52), 0xFF404040);
                line(g, 49, 28, 40, 10, 1.2f, 0xFF404040);
                line(g, 51, 28, 60, 10, 1.2f, 0xFF404040);
                break;
            case Catalog.SP_ORB:
                glow(g, 50, 50, 48, 0xFFFFFF, 0xC0);
                radial(g, 50, 50, 22, 0xFFFFFFFF, 0x60FFFFFF);
                break;
            case Catalog.SP_PUFF:
            default:
                g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(50, 50), 50, new float[]{0, 0.4f, 0.75f, 1},
                        new java.awt.Color[]{c(0xB0FFFFFF), c(0x70FFFFFF), c(0x20FFFFFF), c(0x00FFFFFF)}));
                g.fill(new Ellipse2D.Float(0, 0, 100, 100));
                break;
        }
    }

    // ------------------------------------------------------------------ wings (4096 x 2048: root at the left, tip at the right)

    /** The wing's picture as a texture (white until it is painted), for drawing outside GL (the minigames). */
    public static net.minecraft.resources.ResourceLocation wingTexture(Cosmetic c) { return HiTex.location("wing_" + c.id, 4096, 2048, wingPainter(c)); }

    public static void bindWing(Cosmetic c) { HiTex.bind("wing_" + c.id, 4096, 2048, wingPainter(c)); }

    private static HiTex.Painter wingPainter(final Cosmetic c) {
        return new HiTex.Painter() {
            public void paint(Graphics2D g, int w, int h) {
                g.scale(w / 200f, h / 100f);         // 200 x 100 units
                switch (c.style) {
                    case Catalog.W_FEATHER: feathers(g, c); break;
                    case Catalog.W_MEMBRANE: membrane(g, c); break;
                    case Catalog.W_BUTTERFLY: butterfly(g, c); break;
                    case Catalog.W_CRYSTAL: crystal(g, c); break;
                    case Catalog.W_BLADES: blades(g, c); break;
                    default: mech(g, c); break;
                }
            }
        };
    }

    /** Wing outline top edge: from the shoulder (0, 22) arcing up to the tip (196, 6). */
    private static float wingTop(float x) { return 22 - (float) Math.sin(x / 196 * Math.PI * 0.62) * 18; }

    private static void feathers(Graphics2D g, Cosmetic c) {
        int base = c.c(0), mid = c.c(1), tip = c.c(2), edge = c.c(3);
        // long primaries hanging from the arm, longest near the tip
        for (int row = 2; row >= 0; row--) {
            int n = 13 - row * 3;
            for (int i = n - 1; i >= 0; i--) {
                float x = 8 + (188f - row * 46) * (i + 0.5f) / n + row * 10;
                float top = wingTop(x) + 2 + row * 6;
                float len = row == 0 ? 34 + i * 4.6f : row == 1 ? 28 + i * 2.2f : 20 + i * 1.6f;
                float wid = row == 0 ? 15 : row == 1 ? 13 : 11;
                double ang = Math.toRadians(row == 0 ? 8 + i * 4.8 : 10 + i * 3);
                AffineTransform save = g.getTransform();
                g.translate(x, top);
                g.rotate(-ang);
                GeneralPath f = new GeneralPath();
                f.moveTo(-wid * 0.35f, 0);
                f.curveTo(-wid * 0.6f, len * 0.4f, -wid * 0.4f, len * 0.85f, 0, len);
                f.curveTo(wid * 0.45f, len * 0.86f, wid * 0.55f, len * 0.4f, wid * 0.35f, 0);
                f.closePath();
                int a = Paint.mix(base, mid, (float) i / n), b = Paint.mix(mid, tip, row == 0 ? 0.9f : 0.5f);
                g.setPaint(new GradientPaint(0, 0, c(a), 0, len, c(b)));
                g.fill(f);
                line(g, 0, 1, wid * 0.05f, len * 0.94f, 0.7f, c(edge, 0xC0).getRGB());
                for (int k = 1; k < 9; k++) {
                    float y = len * k / 10f;
                    line(g, 0, y, -wid * 0.3f, y + 3, 0.25f, 0x20000000);
                    line(g, 0, y, wid * 0.3f, y + 3, 0.25f, 0x20000000);
                }
                stroke(g, f, 0.4f, 0x30000000);
                g.setTransform(save);
            }
        }
        // small coverts along the arm
        for (int i = 0; i < 22; i++) {
            float x = 4 + i * 8.8f, top = wingTop(x);
            GeneralPath f = new GeneralPath();
            f.moveTo(x - 6, top); f.quadTo(x - 7, top + 10, x, top + 13); f.quadTo(x + 7, top + 10, x + 6, top); f.closePath();
            g.setPaint(new GradientPaint(0, top, c(base), 0, top + 13, c(Paint.mix(base, mid, 0.3f))));
            g.fill(f);
            stroke(g, f, 0.35f, 0x22000000);
        }
        GeneralPath arm = new GeneralPath();
        arm.moveTo(0, 22);
        for (float x = 0; x <= 196; x += 4) arm.lineTo(x, wingTop(x));
        stroke(g, arm, 2.6f, base | 0xFF000000);
        stroke(g, arm, 0.8f, c(edge, 0xA0).getRGB());
    }

    private static void membrane(Graphics2D g, Cosmetic c) {
        int skin = c.c(0), dark = c.c(1), bone = c.c(2), vein = c.c(3);
        float jx = 92, jy = wingTop(92);
        float[][] tips = {{196, 6}, {180, 74}, {150, 96}, {112, 98}, {70, 92}};
        GeneralPath m = new GeneralPath();
        m.moveTo(0, 22);
        for (float x = 0; x <= jx; x += 4) m.lineTo(x, wingTop(x));
        m.lineTo(tips[0][0], tips[0][1]);
        for (int i = 1; i < tips.length; i++) {
            float px = tips[i - 1][0], py = tips[i - 1][1], nx = tips[i][0], ny = tips[i][1];
            m.quadTo((px + nx) / 2 - 8, (py + ny) / 2 - 12, nx, ny);
        }
        m.quadTo(30, 70, 0, 40);
        m.closePath();
        g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(jx, jy), 120, new float[]{0, 1},
                new java.awt.Color[]{c(skin, 0xF0), c(dark, 0xF0)}));
        g.fill(m);
        g.setClip(m);
        for (int i = 0; i < 40; i++) {
            float x = rnd(i, 3) * 190, y = 20 + rnd(i, 4) * 70;
            line(g, x, y, x + (rnd(i, 5) - 0.5f) * 18, y + rnd(i, 6) * 14, 0.5f, c(vein, 0x50).getRGB());
        }
        g.setClip(null);
        stroke(g, m, 1.0f, c(bone, 0xC0).getRGB());
        GeneralPath arm = new GeneralPath();
        arm.moveTo(0, 22);
        for (float x = 0; x <= jx; x += 4) arm.lineTo(x, wingTop(x));
        stroke(g, arm, 4.2f, bone | 0xFF000000);
        for (float[] t : tips) {
            line(g, jx, jy, t[0], t[1], 2.4f, bone | 0xFF000000);
            line(g, jx, jy, t[0], t[1], 0.8f, c(vein, 0x70).getRGB());
        }
        disc(g, jx, jy, 4, bone | 0xFF000000);
        GeneralPath claw = new GeneralPath();
        claw.moveTo(jx - 2, jy - 3); claw.quadTo(jx + 2, jy - 12, jx + 8, jy - 10); claw.quadTo(jx + 3, jy - 7, jx + 3, jy - 2); claw.closePath();
        fill(g, claw, 0xFFE8E0D0);
    }

    private static void butterfly(Graphics2D g, Cosmetic c) {
        int a = c.c(0), b = c.c(1), ink = c.c(2), dot = c.c(3);
        boolean pixie = c.id.equals("pixie"), luna = c.id.equals("luna");
        int alpha = pixie ? 0xA0 : 0xFF;
        GeneralPath fore = new GeneralPath();
        fore.moveTo(0, 30); fore.curveTo(40, -4, 150, -6, 192, 10); fore.curveTo(186, 40, 150, 58, 96, 58); fore.curveTo(50, 58, 18, 50, 0, 40); fore.closePath();
        GeneralPath hind = new GeneralPath();
        hind.moveTo(0, 42); hind.curveTo(40, 50, 120, 56, 126, 74);
        if (luna) { hind.curveTo(130, 84, 150, 92, 160, 99); hind.curveTo(140, 96, 118, 92, 96, 92); }
        else hind.curveTo(128, 90, 90, 98, 60, 92);
        hind.curveTo(30, 86, 8, 66, 0, 50); hind.closePath();
        for (GeneralPath p : new GeneralPath[]{hind, fore}) {
            g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Float(0, 40), 200, new float[]{0, 1},
                    new java.awt.Color[]{c(a, alpha), c(b, alpha)}));
            g.fill(p);
            if (pixie) {
                java.awt.Shape old = g.getClip();
                g.setClip(p);
                for (int i = 0; i < 6; i++) {
                    int col = Mesh.hsb(i / 6f, 0.35f, 1f);
                    g.setPaint(new GradientPaint(i * 34, 0, c(col, 0), i * 34 + 30, 100, c(col, 0x50)));
                    g.fill(new Rectangle2D.Float(i * 34, 0, 34, 100));
                }
                g.setClip(old);
            }
        }
        // veins
        java.awt.Shape old = g.getClip();
        g.setClip(fore);
        for (int i = 0; i < 9; i++) {
            GeneralPath v = new GeneralPath();
            v.moveTo(0, 34);
            float ex = 30 + i * 20, ey = i < 5 ? 2 + i * 2 : 14 + (i - 5) * 12;
            v.quadTo(ex * 0.5f, 30, ex, ey);
            stroke(g, v, pixie ? 0.8f : 2.4f, c(ink, pixie ? 0x70 : 0xF0).getRGB());
        }
        g.setClip(hind);
        for (int i = 0; i < 6; i++) {
            GeneralPath v = new GeneralPath();
            v.moveTo(0, 46);
            v.quadTo(40 + i * 10, 50 + i * 4, 60 + i * 14, 70 + i * 4);
            stroke(g, v, pixie ? 0.8f : 2.0f, c(ink, pixie ? 0x70 : 0xF0).getRGB());
        }
        g.setClip(old);
        if (!pixie && !luna) {           // dark borders with white dots
            stroke(g, fore, 9, ink | 0xFF000000);
            stroke(g, hind, 9, ink | 0xFF000000);
            for (int i = 0; i < 14; i++) {
                float t = i / 13f;
                disc(g, 40 + t * 148, 6 + (float) Math.sin(t * 3) * 3 + t * 6, 1.8f, dot | 0xFF000000);
                disc(g, 20 + t * 100, 88 - t * 14 + (float) Math.sin(t * 6) * 2, 1.6f, dot | 0xFF000000);
            }
        } else {
            stroke(g, fore, pixie ? 1.2f : 2.4f, c(luna ? dot : 0xFFFFFF, pixie ? 0xC0 : 0xFF).getRGB());
            stroke(g, hind, pixie ? 1.2f : 2.4f, c(luna ? dot : 0xFFFFFF, pixie ? 0xC0 : 0xFF).getRGB());
        }
        if (luna) {
            radial(g, 120, 34, 9, dot | 0xFF000000, ink | 0xFF000000);
            ring(g, 120, 34, 9, 1.4f, 0xFF3A2A1A);
            disc(g, 122, 32, 2.4f, 0xE0FFFFFF);
        }
    }

    private static void crystal(Graphics2D g, Cosmetic c) {
        int light = c.c(0), deep = c.c(1), edge = c.c(2), core = c.c(3);
        for (int i = 0; i < 15; i++) {
            float x = 6 + i * 12.6f, top = wingTop(x) + 2;
            float len = 30 + (float) Math.sin(i * 0.5) * 10 + i * 3.4f;
            double ang = Math.toRadians(6 + i * 3.2);
            AffineTransform save = g.getTransform();
            g.translate(x, top);
            g.rotate(-ang);
            GeneralPath sh = new GeneralPath();
            sh.moveTo(-6, 0); sh.lineTo(-7, len * 0.7f); sh.lineTo(0, len); sh.lineTo(7, len * 0.72f); sh.lineTo(6, 0); sh.closePath();
            g.setPaint(new GradientPaint(-6, 0, c(light, 0xE0), 6, len, c(deep, 0xD0)));
            g.fill(sh);
            GeneralPath facet = new GeneralPath();
            facet.moveTo(0, 0); facet.lineTo(-7, len * 0.7f); facet.lineTo(0, len); facet.closePath();
            fill(g, facet, 0x40FFFFFF);
            stroke(g, sh, 0.7f, edge | 0xFF000000);
            line(g, 0, 0, 0, len, 0.4f, c(core, 0x90).getRGB());
            g.setTransform(save);
        }
        GeneralPath arm = new GeneralPath();
        arm.moveTo(0, 22);
        for (float x = 0; x <= 196; x += 4) arm.lineTo(x, wingTop(x));
        stroke(g, arm, 3.6f, c(light, 0xF0).getRGB());
        stroke(g, arm, 1.0f, edge | 0xFF000000);
        for (int i = 0; i < 18; i++) glow(g, rnd(i, 41) * 190, wingTop(rnd(i, 41) * 190) + rnd(i, 42) * 60, 3, 0xFFFFFF, 0xC0);
    }

    private static void blades(Graphics2D g, Cosmetic c) {
        int a = c.c(0), b = c.c(1), edge = c.c(2), glowC = c.c(3);
        glow(g, 8, 30, 60, glowC, 0x50);
        for (int i = 0; i < 9; i++) {
            double ang = Math.toRadians(-22 + i * 11);
            float len = 190 - Math.abs(i - 2) * 14;
            AffineTransform save = g.getTransform();
            g.translate(2, 30);
            g.rotate(ang);
            GeneralPath bl = new GeneralPath();
            bl.moveTo(0, -3); bl.quadTo(len * 0.5f, -7, len, 0); bl.quadTo(len * 0.5f, 6, 0, 3); bl.closePath();
            g.setPaint(new GradientPaint(0, 0, c(a), len, 0, c(b, 0x60)));
            g.fill(bl);
            line(g, 4, -1.5f, len * 0.9f, -0.5f, 0.8f, c(edge, 0xC0).getRGB());
            g.setTransform(save);
        }
    }

    private static void mech(Graphics2D g, Cosmetic c) {
        int plate = c.c(0), dark = c.c(1), seam = c.c(2), alt = c.c(3);
        for (int i = 0; i < 7; i++) {
            float x0 = 2 + i * 27, x1 = x0 + 25;
            float t0 = wingTop(x0) + 2, t1 = wingTop(x1) + 2;
            float len0 = 36 + i * 7, len1 = 34 + i * 7;
            GeneralPath p = new GeneralPath();
            p.moveTo(x0, t0); p.lineTo(x1, t1); p.lineTo(x1 + 4, t1 + len1); p.lineTo(x0 + 6, t0 + len0 + 6); p.closePath();
            g.setPaint(new GradientPaint(x0, t0, c(plate), x1, t1 + len1, c(dark)));
            g.fill(p);
            stroke(g, p, 1.2f, 0xFF0A0A0E);
            line(g, x0 + 3, t0 + 6, x1 - 1, t1 + 6, 1.1f, (i % 2 == 0 ? seam : alt) | 0xFF000000);
            line(g, x0 + 5, t0 + len0 * 0.75f, x1 + 2, t1 + len1 * 0.75f, 0.8f, c(i % 2 == 0 ? seam : alt, 0xC0).getRGB());
            for (int k = 0; k < 3; k++) disc(g, x0 + 6 + k * 7, t0 + 12, 0.9f, 0x60FFFFFF);
        }
        GeneralPath arm = new GeneralPath();
        arm.moveTo(0, 22);
        for (float x = 0; x <= 196; x += 4) arm.lineTo(x, wingTop(x));
        stroke(g, arm, 5, 0xFF2A2E38);
        stroke(g, arm, 1.2f, seam | 0xFF000000);
    }

    // ------------------------------------------------------------------ bandanas (4096 x 1024, tiling left to right)

    public static void bindBandana(Cosmetic c) { HiTex.bind("bandana_" + c.id, 4096, 1024, bandanaPainter(c)); }

    private static HiTex.Painter bandanaPainter(final Cosmetic c) {
        return new HiTex.Painter() {
            public void paint(Graphics2D g, int w, int h) {
                g.scale(w / 400f, h / 100f);       // 400 x 100 units, repeats every 100 across
                int base = c.c(0), ink = c.c(1), alt = c.c(2);
                vGrad(g, 0, 0, 400, 100, base, Paint.dark(base, 0.88f));
                for (int rep = -1; rep <= 4; rep++) {
                    Graphics2D d = (Graphics2D) g.create();
                    d.translate(rep * 100, 0);
                    bandanaTile(d, c.id, base, ink, alt);
                    d.dispose();
                }
                // hemmed edges top and bottom
                line(g, 0, 3, 400, 3, 0.6f, c(ink, 0x90).getRGB());
                line(g, 0, 97, 400, 97, 0.6f, c(ink, 0x90).getRGB());
            }

            public void post(int[] px, int w, int h) {
                if (c.id.equals("camo")) camo(px, w, h, c);
                Paint.weave(px, w, h, w / 400f * 8, 0, 0, 50, 13, 0.1f);
            }
        };
    }

    private static void bandanaTile(Graphics2D g, String id, int base, int ink, int alt) {
        switch (id) {
            case "paisley_red": case "paisley_navy":
                for (int i = 0; i < 4; i++) {
                    float x = 14 + (i % 2) * 50, y = 22 + (i / 2) * 48;
                    paisley(g, x, y, 18, i * 1.3, ink, alt);
                }
                for (int i = 0; i < 14; i++) disc(g, rnd(i, 8) * 100, rnd(i, 9) * 100, 1.4f, ink | 0xFF000000);
                break;
            case "checker":
                for (int y = 0; y < 100; y += 12) for (int x = 0; x < 100; x += 12)
                    if (((x + y) / 12) % 2 == 0) fill(g, new Rectangle2D.Float(x + 2, y + 2, 12, 12), ink | 0xFF000000);
                break;
            case "sakura":
                for (int i = 0; i < 6; i++) flower(g, 10 + (i % 3) * 34 + (i / 3) * 16, 24 + (i / 3) * 46, 11, ink | 0xFF000000, alt | 0xFF000000, i);
                for (int i = 0; i < 10; i++) fill(g, leaf(rnd(i, 3) * 100, rnd(i, 4) * 100, 6, 3.4f, i), c(ink, 0xA0).getRGB());
                break;
            case "sunprint":
                for (int i = 0; i < 6; i++) {
                    float x = 12 + (i % 3) * 34, y = 26 + (i / 3) * 46 + (i % 2) * 6;
                    for (int r = 0; r < 8; r++) { double a = Math.PI * 2 * r / 8; line(g, x + (float) Math.cos(a) * 7, y + (float) Math.sin(a) * 7, x + (float) Math.cos(a) * 11, y + (float) Math.sin(a) * 11, 1.6f, ink | 0xFF000000); }
                    disc(g, x, y, 5.5f, ink | 0xFF000000);
                }
                break;
            case "tiger":
                for (int i = 0; i < 7; i++) {
                    float x = i * 15;
                    GeneralPath s = new GeneralPath();
                    s.moveTo(x, -2); s.quadTo(x + 10, 30, x + 2, 50); s.quadTo(x + 9, 70, x + 4, 102); s.lineTo(x + 9, 102); s.quadTo(x + 14, 70, x + 7, 50); s.quadTo(x + 15, 30, x + 6, -2); s.closePath();
                    fill(g, s, ink | 0xFF000000);
                }
                break;
            case "desert":
                for (int y = 10; y < 100; y += 16) {
                    GeneralPath dn = new GeneralPath();
                    dn.moveTo(0, y);
                    for (float x = 0; x <= 100; x += 2) dn.lineTo(x, y + Math.sin(x / 100 * Math.PI * 2 * 2) * 3);
                    stroke(g, dn, 1.2f, c(ink, 0x80).getRGB());
                }
                break;
            case "mint":
                for (int y = 14; y < 100; y += 22) {
                    GeneralPath wv = new GeneralPath();
                    wv.moveTo(0, y);
                    for (float x = 0; x <= 100; x += 2) wv.lineTo(x, y + Math.sin(x / 100 * Math.PI * 2 * 3) * 5);
                    stroke(g, wv, 3, ink | 0xFF000000);
                }
                break;
            case "midnight":
                for (int i = 0; i < 24; i++) disc(g, rnd(i, 21) * 100, rnd(i, 22) * 100, 0.8f + rnd(i, 23) * 1.4f, ink | 0xFF000000);
                for (int i = 0; i < 4; i++) fill(g, star(rnd(i, 24) * 100, 10 + rnd(i, 25) * 80, 5, 2, 5, 0), alt | 0xFF000000);
                break;
            case "blaze":
                for (int i = 0; i < 5; i++) {
                    float x = i * 20 + 4;
                    GeneralPath f = new GeneralPath();
                    f.moveTo(x, 100); f.curveTo(x - 6, 70, x + 8, 50, x + 4, 12 + (i % 2) * 14); f.curveTo(x + 16, 40, x + 22, 70, x + 18, 100); f.closePath();
                    g.setPaint(new GradientPaint(0, 100, c(alt), 0, 10, c(ink, 0x40)));
                    g.fill(f);
                    GeneralPath core = new GeneralPath();
                    core.moveTo(x + 6, 100); core.curveTo(x + 3, 80, x + 10, 70, x + 9, 50); core.curveTo(x + 16, 70, x + 16, 85, x + 14, 100); core.closePath();
                    fill(g, core, 0xE0FFF4C0);
                }
                break;
            case "aurora":
                for (int band = 0; band < 3; band++) {
                    int col = band == 1 ? alt : ink;
                    for (float x = 0; x < 100; x += 0.6f) {
                        float y0 = 18 + band * 22 + (float) Math.sin(x / 100 * Math.PI * 2 * 2 + band) * 10;
                        g.setPaint(new GradientPaint(0, y0, c(col, 0xA0), 0, y0 + 28, c(col, 0)));
                        g.fill(new Rectangle2D.Float(x, y0, 0.65f, 28));
                    }
                }
                break;
            case "storm":
                for (int i = 0; i < 6; i++) radial(g, rnd(i, 31) * 100, rnd(i, 32) * 100, 18, Paint.mix(base, 0xFFFFFF, 0.2f) | 0xFF000000, c(base, 0).getRGB());
                GeneralPath bolt = new GeneralPath();
                bolt.moveTo(56, 4); bolt.lineTo(40, 48); bolt.lineTo(52, 48); bolt.lineTo(38, 96); bolt.lineTo(64, 40); bolt.lineTo(52, 40); bolt.lineTo(64, 4); bolt.closePath();
                glow(g, 50, 50, 30, ink, 0x70);
                fill(g, bolt, ink | 0xFF000000);
                break;
            case "cipher": {
                g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 9));
                String glyphs = "01ABCDEF<>[]{}#$%&*+=";
                for (int col = 0; col < 12; col++) {
                    for (int row = 0; row < 11; row++) {
                        char ch = glyphs.charAt((int) (rnd(col * 31 + row, 41) * glyphs.length()));
                        float fade = 1 - ((row + col * 3) % 11) / 11f;
                        g.setPaint(c(row % 4 == 0 ? alt : ink, (int) (60 + 195 * fade)));
                        g.drawString(String.valueOf(ch), col * 8.4f + 1, row * 9.4f + 9);
                    }
                }
                break;
            }
            case "gale":
                for (int i = 0; i < 9; i++) {
                    float y = 6 + i * 11;
                    GeneralPath s = new GeneralPath();
                    s.moveTo(0, y);
                    s.curveTo(30, y - 6, 60, y + 6, 100, y);
                    stroke(g, s, 1.4f + (i % 3), c(i % 2 == 0 ? ink : alt, 0xA0).getRGB());
                }
                break;
            default: break;
        }
    }

    private static void paisley(Graphics2D g, float x, float y, float s, double rot, int ink, int alt) {
        AffineTransform save = g.getTransform();
        g.translate(x, y);
        g.rotate(rot);
        GeneralPath p = new GeneralPath();
        p.moveTo(0, -s);
        p.curveTo(s * 0.9f, -s * 0.6f, s * 0.8f, s * 0.6f, 0, s * 0.6f);
        p.curveTo(-s * 0.7f, s * 0.6f, -s * 0.7f, -s * 0.1f, -s * 0.1f, -s * 0.2f);
        p.curveTo(-s * 0.4f, -s * 0.5f, -s * 0.2f, -s * 0.8f, 0, -s);
        p.closePath();
        stroke(g, p, 1.6f, ink | 0xFF000000);
        g.scale(0.6, 0.6);
        g.translate(s * 0.1f, s * 0.15f);
        stroke(g, p, 1.6f, ink | 0xFF000000);
        g.scale(0.5, 0.5);
        fill(g, p, ink | 0xFF000000);
        g.setTransform(save);
        for (int i = 0; i < 6; i++) {
            double a = rot + i * 0.6;
            disc(g, x + (float) Math.cos(a) * s * 1.2f, y + (float) Math.sin(a) * s * 1.2f, 1.0f, ink | 0xFF000000);
        }
    }

    private static void camo(int[] px, int w, int h, Cosmetic c) {
        int[] cols = {c.c(0), c.c(1), c.c(2), Paint.dark(c.c(1), 0.6f)};
        float unit = w / 400f;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float u = (x / unit) % 100, v = y / unit;
                float n0 = Paint.fbm(u * 0.06f, v * 0.06f, 4, 3), n1 = Paint.fbm(u * 0.07f + 50, v * 0.07f, 4, 4), n2 = Paint.fbm(u * 0.09f, v * 0.09f + 70, 3, 5);
                int col = n2 > 0.6f ? cols[3] : n1 > 0.55f ? cols[2] : n0 > 0.5f ? cols[1] : cols[0];
                px[y * w + x] = col | 0xFF000000;
            }
        }
    }

    // ------------------------------------------------------------------ scarves (4096 x 1024 knit)

    public static void bindScarf(Cosmetic c) { HiTex.bind("scarf_" + c.id, 4096, 1024, scarfPainter(c)); }

    private static HiTex.Painter scarfPainter(final Cosmetic c) {
        return new HiTex.Painter() {
            public void paint(Graphics2D g, int w, int h) {
                g.scale(w / 400f, h / 100f);
                int a = c.c(0), b = c.c(1), x = c.c(2);
                vGrad(g, 0, 0, 400, 100, a, Paint.dark(a, 0.92f));
                switch (c.id) {
                    case "candy": case "navy":
                        for (int s = 0; s < 400; s += 40) fill(g, new Rectangle2D.Float(s, 0, 18, 100), b | 0xFF000000);
                        if (c.id.equals("navy")) for (int s = 0; s < 400; s += 40) fill(g, new Rectangle2D.Float(s + 27, 0, 4, 100), x | 0xFF000000);
                        break;
                    case "tartan":
                        for (int s = 0; s < 400; s += 50) { fill(g, new Rectangle2D.Float(s, 0, 20, 100), c(b, 0xB0).getRGB()); fill(g, new Rectangle2D.Float(s + 32, 0, 3, 100), x | 0xFF000000); }
                        for (int s = 0; s < 100; s += 50) { fill(g, new Rectangle2D.Float(0, s, 400, 20), c(b, 0x90).getRGB()); fill(g, new Rectangle2D.Float(0, s + 32, 400, 3), x | 0xFF000000); }
                        break;
                    case "sunset":
                        g.setPaint(new java.awt.LinearGradientPaint(0, 0, 400, 0, new float[]{0, 0.5f, 1}, new java.awt.Color[]{c(a), c(b), c(x)}));
                        g.fill(new Rectangle2D.Float(0, 0, 400, 100));
                        break;
                    case "snowflake":
                        for (int i = 0; i < 16; i++) {
                            float cx = 12 + i * 25, cy = i % 2 == 0 ? 30 : 70;
                            for (int k = 0; k < 6; k++) { double an = Math.PI * k / 3; line(g, cx, cy, cx + (float) Math.cos(an) * 9, cy + (float) Math.sin(an) * 9, 1.8f, b | 0xFF000000); }
                        }
                        fill(g, new Rectangle2D.Float(0, 0, 400, 6), b | 0xFF000000);
                        fill(g, new Rectangle2D.Float(0, 94, 400, 6), b | 0xFF000000);
                        break;
                    case "mint":
                        for (int i = 0; i < 260; i++) fill(g, new Rectangle2D.Float(rnd(i, 3) * 400, rnd(i, 4) * 100, 2.6f, 1.4f), b | 0xFF000000);
                        break;
                    case "rainbow": {
                        int[] rb = {0xFFFF3D3D, 0xFFFF9A3D, 0xFFFFE03D, 0xFF5AE05A, 0xFF3DA0FF, 0xFF6A5AFF, 0xFFC05AFF};
                        for (int s = 0; s < 400; s += 7 * 14) for (int k = 0; k < 7; k++) fill(g, new Rectangle2D.Float(s + k * 14, 0, 14, 100), rb[k]);
                        break;
                    }
                    case "berry":
                        for (int s = 0; s < 400; s += 25) line(g, s, 0, s, 100, 1.2f, b | 0xFF000000);
                        break;
                    case "cream":
                        for (int s = 10; s < 400; s += 40) {
                            for (int y = 0; y < 100; y += 16) {
                                GeneralPath cab = new GeneralPath();
                                cab.moveTo(s, y); cab.curveTo(s + 12, y + 4, s + 12, y + 12, s, y + 16);
                                stroke(g, cab, 4, 0x30000000);
                                GeneralPath cab2 = new GeneralPath();
                                cab2.moveTo(s + 10, y); cab2.curveTo(s - 2, y + 4, s - 2, y + 12, s + 10, y + 16);
                                stroke(g, cab2, 4, 0x40FFFFFF);
                            }
                        }
                        break;
                    case "autumn":
                        for (int i = 0; i < 30; i++) fill(g, leaf(rnd(i, 7) * 400, rnd(i, 8) * 100, 14, 7, rnd(i, 9) * 6), (i % 2 == 0 ? b : x) | 0xFF000000);
                        break;
                    case "ocean":
                        for (int y = 12; y < 100; y += 22) {
                            GeneralPath wv = new GeneralPath();
                            wv.moveTo(0, y);
                            for (float px = 0; px <= 400; px += 3) wv.lineTo(px, y + Math.sin(px / 25.0) * 6);
                            stroke(g, wv, 4, b | 0xFF000000);
                        }
                        break;
                    case "forest":
                        for (int i = 0; i < 20; i++) {
                            float px = 10 + i * 20;
                            GeneralPath t = new GeneralPath();
                            t.moveTo(px, 26); t.lineTo(px + 8, 50); t.lineTo(px + 3, 50); t.lineTo(px + 10, 72); t.lineTo(px - 10, 72); t.lineTo(px - 3, 50); t.lineTo(px - 8, 50); t.closePath();
                            fill(g, t, b | 0xFF000000);
                        }
                        fill(g, new Rectangle2D.Float(0, 84, 400, 5), b | 0xFF000000);
                        fill(g, new Rectangle2D.Float(0, 10, 400, 5), b | 0xFF000000);
                        break;
                    case "royal":
                        for (int s = 0; s < 400; s += 50) fill(g, new Rectangle2D.Float(s, 0, 4, 100), b | 0xFF000000);
                        break;
                    default:
                        for (int s = 0; s < 400; s += 60) fill(g, new Rectangle2D.Float(s, 0, 6, 100), c(b, 0x60).getRGB());
                        break;
                }
            }

            public void post(int[] px, int w, int h) { Paint.knit(px, w, h, w / 400f, 0.42f, 0.9f); }
        };
    }
}
