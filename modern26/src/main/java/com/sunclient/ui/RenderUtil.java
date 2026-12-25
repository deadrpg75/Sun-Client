package com.sunclient.ui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * The 1.8.9 Sun Client drawing kit on 1.21.11: the same calls (rect, roundedRect, circle, arc, gradients, beam…)
 * with float coordinates. Shapes are built as quads (fans become degenerate quads) and submitted to the GUI render
 * state of the frame being drawn, so they batch and clip like vanilla GUI elements.
 */
public final class RenderUtil {
    private RenderUtil() {}

    /** The GuiGraphicsExtractor of the frame being drawn (set by SunScreen / the HUD before drawing). */
    public static GuiGraphicsExtractor G;

    public static final int ACCENT = 0xFFC8714B, TEXT = 0xFFF2EFE8, MUTED = 0xFF93A1AD, GREEN = 0xFF7FB069, RED = 0xFFFF453A;

    // ------------------------------------------------------------------ the shape element

    private static final class Shape implements GuiElementRenderState {
        final float[] xy; final int[] col; final int n;
        final Matrix3x2f pose; final ScreenRectangle scissor, bounds;
        Shape(float[] xy, int[] col, int n, Matrix3x2fc pose, ScreenRectangle scissor) {
            this.xy = xy; this.col = col; this.n = n; this.pose = new Matrix3x2f(pose); this.scissor = scissor;
            float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                x0 = Math.min(x0, xy[i * 2]); x1 = Math.max(x1, xy[i * 2]);
                y0 = Math.min(y0, xy[i * 2 + 1]); y1 = Math.max(y1, xy[i * 2 + 1]);
            }
            ScreenRectangle b = new ScreenRectangle((int) Math.floor(x0), (int) Math.floor(y0),
                    Math.max(1, (int) Math.ceil(x1 - Math.floor(x0))), Math.max(1, (int) Math.ceil(y1 - Math.floor(y0)))).transformMaxBounds(this.pose);
            this.bounds = scissor != null ? scissor.intersection(b) : b;
        }
        @Override public void buildVertices(VertexConsumer v) {
            for (int i = 0; i < n; i++) v.addVertexWith2DPose(pose, xy[i * 2], xy[i * 2 + 1]).setColor(col[i]);
        }
        @Override public net.minecraft.client.gui.GuiPipeline pipeline() { return net.minecraft.client.gui.GuiPipeline.DEFAULT; }
        @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        @Override public ScreenRectangle scissorArea() { return scissor; }
        @Override public ScreenRectangle bounds() { return bounds; }
    }

    /** Collects quad vertices for one shape. */
    private static final class Quads {
        float[] xy = new float[64]; int[] col = new int[32]; int n;
        void v(float x, float y, int c) {
            if (n * 2 + 2 > xy.length) { xy = java.util.Arrays.copyOf(xy, xy.length * 2); col = java.util.Arrays.copyOf(col, col.length * 2); }
            xy[n * 2] = x; xy[n * 2 + 1] = y; col[n] = c; n++;
        }
        /** Adds a quad, flipping it when needed so every quad faces the same way (the GUI pipeline culls back faces). */
        void quad(float ax, float ay, int ac, float bx, float by, int bc, float cx, float cy, int cc, float dx, float dy, int dc) {
            float cross = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
            if (cross == 0) cross = (cx - ax) * (dy - ay) - (cy - ay) * (dx - ax);
            if (cross > 0) { v(ax, ay, ac); v(dx, dy, dc); v(cx, cy, cc); v(bx, by, bc); }
            else { v(ax, ay, ac); v(bx, by, bc); v(cx, cy, cc); v(dx, dy, dc); }
        }
        void tri(float ax, float ay, float bx, float by, float cx, float cy, int c) { quad(ax, ay, c, bx, by, c, cx, cy, c, cx, cy, c); }
        void submit() {
            GuiGraphicsExtractor g = G;
            if (g == null || n == 0) return;
            g.guiRenderState.addGuiElement(new Shape(xy, col, n, g.pose(), g.scissorStack.peek()));
        }
    }

    /** Plain quads built elsewhere: four corners (top left, bottom left, bottom right, top right) and four colours each. */
    static void quads(float[] xy, int[] col) {
        GuiGraphicsExtractor g = G;
        if (g == null || col.length == 0) return;
        g.guiRenderState.addGuiElement(new Shape(xy, col, col.length, g.pose(), g.scissorStack.peek()));
    }

    /** Quads of one texture, kept between frames. */
    static final class Tex {
        private final net.minecraft.resources.Identifier id;
        private float[] v = new float[1024];      // x, y, u, v
        private int[] col = new int[256];
        private int n;
        Tex(net.minecraft.resources.Identifier id) { this.id = id; }
        void clear() { v = new float[1024]; col = new int[256]; n = 0; }
        void quad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy, float u0, float v0, float u1, float v1, int c) {
            if (n + 4 > col.length) { v = java.util.Arrays.copyOf(v, v.length * 2); col = java.util.Arrays.copyOf(col, col.length * 2); }
            put(ax, ay, u0, v0, c); put(bx, by, u0, v1, c); put(cx, cy, u1, v1, c); put(dx, dy, u1, v0, c);
        }
        /** Four corners in either direction (the GUI pipeline drops quads that face away). */
        void any(float[] q, float u0, float v0, float u1, float v1, int c) {
            float cross = (q[2] - q[0]) * (q[5] - q[1]) - (q[3] - q[1]) * (q[4] - q[0]);
            if (cross == 0) cross = (q[4] - q[0]) * (q[7] - q[1]) - (q[5] - q[1]) * (q[6] - q[0]);
            if (n + 4 > col.length) { v = java.util.Arrays.copyOf(v, v.length * 2); col = java.util.Arrays.copyOf(col, col.length * 2); }
            put(q[0], q[1], u0, v0, c);
            if (cross > 0) { put(q[6], q[7], u1, v0, c); put(q[4], q[5], u1, v1, c); put(q[2], q[3], u0, v1, c); }
            else { put(q[2], q[3], u0, v1, c); put(q[4], q[5], u1, v1, c); put(q[6], q[7], u1, v0, c); }
        }
        private void put(float x, float y, float tu, float tv, int c) { v[n * 4] = x; v[n * 4 + 1] = y; v[n * 4 + 2] = tu; v[n * 4 + 3] = tv; col[n++] = c; }
        void draw() {
            GuiGraphicsExtractor g = G;
            if (g == null || n == 0) return;
            var tex = Minecraft.getInstance().getTextureManager().getTexture(id);
            g.guiRenderState.addGuiElement(new TexShape(v, col, n, g.pose(), g.scissorStack.peek(), TextureSetup.singleTexture(tex.textureView(), tex.sampler())));
        }
    }

    private static final class TexShape implements GuiElementRenderState {
        final float[] at; final int[] col; final int n;
        final Matrix3x2f pose; final ScreenRectangle scissor, bounds; final TextureSetup texture;
        TexShape(float[] at, int[] col, int n, Matrix3x2fc pose, ScreenRectangle scissor, TextureSetup texture) {
            this.at = at; this.col = col; this.n = n; this.pose = new Matrix3x2f(pose); this.scissor = scissor; this.texture = texture;
            ScreenRectangle b = new ScreenRectangle(0, 0, G.guiWidth(), G.guiHeight());
            this.bounds = scissor != null ? scissor.intersection(b) : b;
        }
        @Override public void buildVertices(VertexConsumer out) {
            for (int i = 0; i < n; i++) out.addVertexWith2DPose(pose, at[i * 4], at[i * 4 + 1]).setUv(at[i * 4 + 2], at[i * 4 + 3]).setColor(col[i]);
        }
        @Override public net.minecraft.client.gui.GuiPipeline pipeline() { return net.minecraft.client.gui.GuiPipeline.TEXTURED; }
        @Override public TextureSetup textureSetup() { return texture; }
        @Override public ScreenRectangle scissorArea() { return scissor; }
        @Override public ScreenRectangle bounds() { return bounds; }
    }

    private static boolean visible(int c) { return (c >>> 24) != 0; }

    // ------------------------------------------------------------------ shapes

    public static void rect(float x, float y, float w, float h, int color) {
        if (w <= 0 || h <= 0 || !visible(color)) return;
        Quads q = new Quads();
        q.quad(x, y, color, x, y + h, color, x + w, y + h, color, x + w, y, color);
        q.submit();
    }

    /** Rounded rectangle with a soft one-pixel edge. */
    public static void roundedRect(float x, float y, float w, float h, float r, int color) {
        if (w <= 0 || h <= 0 || !visible(color)) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
        if (r < 0.3f) { rect(x, y, w, h, color); return; }
        float f = Math.min(pixel() / poseScale(), Math.min(w, h) / 2f), in = f / 2f;
        int seg = r < 1.5f ? 3 : r < 8 ? 6 : 12, clear = color & 0x00FFFFFF;
        Quads q = new Quads();
        float cx = x + w / 2f, cy = y + h / 2f, px = 0, py = 0, ox = 0, oy = 0;
        for (int k = 0; k <= 4 * (seg + 1); k++) {
            int c = (k / (seg + 1)) % 4, i = k % (seg + 1);
            float mx = c == 0 || c == 1 ? x + w - r : x + r, my = c == 0 || c == 3 ? y + r : y + h - r;
            double an = Math.toRadians(-90 + c * 90 + 90.0 * i / seg);
            float cs = (float) Math.cos(an), sn = (float) Math.sin(an);
            float nx = mx + cs * (r - in), ny = my + sn * (r - in), ex = mx + cs * (r + in), ey = my + sn * (r + in);
            if (k > 0) {
                q.tri(cx, cy, px, py, nx, ny, color);
                q.quad(px, py, color, ox, oy, clear, ex, ey, clear, nx, ny, color);
            }
            px = nx; py = ny; ox = ex; oy = ey;
        }
        q.submit();
    }


    // ------------------------------------------------------------------ smooth boxes (gradients, borders, soft shadows)

    private static final int SHAPE_SEG = 10;

    /** Points around a rounded box pushed out by {@code off} (in when negative), 4 x (SHAPE_SEG + 1) of them. */
    private static float[] path(float x, float y, float w, float h, float r, float off) {
        off = Math.max(off, -Math.min(w, h) / 2f + 0.01f);           // never turn inside out
        float rr = Math.max(0, r + off);
        float ix = x + r, iy = y + r, ax = x + w - r, ay = y + h - r;   // corner centres
        float[] p = new float[4 * (SHAPE_SEG + 1) * 2];
        int k = 0;
        for (int c = 0; c < 4; c++) {
            boolean right = c == 0 || c == 1, upper = c == 0 || c == 3;
            float mx = right ? ax : ix, my = upper ? iy : ay;
            for (int i = 0; i <= SHAPE_SEG; i++) {
                if (r + off <= 0) {
                    // radius gone: the corner is the square corner of the box pushed in
                    p[k++] = right ? x + w + off : x - off;
                    p[k++] = upper ? y - off : y + h + off;
                    continue;
                }
                double an = Math.toRadians(-90 + c * 90 + 90.0 * i / SHAPE_SEG);
                p[k++] = mx + (float) Math.cos(an) * rr;
                p[k++] = my + (float) Math.sin(an) * rr;
            }
        }
        return p;
    }

    private static int grad(float py, float y, float h, int top, int bottom) {
        return top == bottom ? top : lerpColor(top, bottom, Math.max(0, Math.min(1, (py - y) / Math.max(0.001f, h))));
    }

    private static int fadeAlpha(int c, float a) { return (Math.round((c >>> 24) * Math.max(0, Math.min(1, a))) << 24) | (c & 0xFFFFFF); }

    /** Strip between two paths; colours per point from the gradient (or fixed when top == bottom). */
    private static void strip(Quads q, float[] a, float[] b, float y, float h, int topA, int botA, int topB, int botB) {
        int n = a.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            q.quad(a[i * 2], a[i * 2 + 1], grad(a[i * 2 + 1], y, h, topA, botA),
                    b[i * 2], b[i * 2 + 1], grad(b[i * 2 + 1], y, h, topB, botB),
                    b[j * 2], b[j * 2 + 1], grad(b[j * 2 + 1], y, h, topB, botB),
                    a[j * 2], a[j * 2 + 1], grad(a[j * 2 + 1], y, h, topA, botA));
        }
    }

    /** A rounded box with a vertical gradient and an inside border bw wide (0 = none), edges anti-aliased per pixel. */
    public static void shapeBox(float x, float y, float w, float h, float r, int top, int bottom, float bw, int border) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
        float px = pixel() / poseScale(), in = Math.min(px / 2f, Math.min(w, h) / 4f);
        boolean edge = bw > 0 && visible(border);
        Quads q = new Quads();
        float inner = edge ? -bw - in : -in;
        if (visible(top) || visible(bottom)) {
            float[] p = path(x, y, w, h, r, inner);
            float cx = x + w / 2f, cy = y + h / 2f;
            int cc = grad(cy, y, h, top, bottom), n = p.length / 2;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                q.quad(cx, cy, cc, p[i * 2], p[i * 2 + 1], grad(p[i * 2 + 1], y, h, top, bottom),
                        p[j * 2], p[j * 2 + 1], grad(p[j * 2 + 1], y, h, top, bottom), cx, cy, cc);
            }
        }
        int ot, ob;
        if (edge) {
            float b0 = -bw + in;
            if (b0 > -in) b0 = -in;
            strip(q, path(x, y, w, h, r, inner), path(x, y, w, h, r, b0), y, h, top, bottom, border, border);
            if (b0 < -in) strip(q, path(x, y, w, h, r, b0), path(x, y, w, h, r, -in), y, h, border, border, border, border);
            ot = ob = border;
        } else { ot = top; ob = bottom; }
        strip(q, path(x, y, w, h, r, -in), path(x, y, w, h, r, in), y, h, ot, ob, ot & 0xFFFFFF, ob & 0xFFFFFF);
        q.submit();
    }

    /** A soft shadow or glow: the box's shape blurred by {@code blur} each way. */
    public static void shapeShadow(float x, float y, float w, float h, float r, float blur, int color) {
        if (w <= 0 || h <= 0 || !visible(color)) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
        blur = Math.max(0.5f, blur);
        int steps = 8;
        Quads q = new Quads();
        float[] first = path(x, y, w, h, r, -blur);
        float cx = x + w / 2f, cy = y + h / 2f;
        int n = first.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            q.quad(cx, cy, color, first[i * 2], first[i * 2 + 1], color, first[j * 2], first[j * 2 + 1], color, cx, cy, color);
        }
        float[] prev = first;
        float prevA = 1;
        for (int k = 1; k <= steps; k++) {
            float d = -blur + 2 * blur * k / steps, t = (d + blur) / (2 * blur), sm = t * t * (3 - 2 * t), a = (1 - sm) * (1 - sm);
            float[] cur = path(x, y, w, h, r, d);
            strip(q, prev, cur, y, h, fadeAlpha(color, prevA), fadeAlpha(color, prevA), fadeAlpha(color, a), fadeAlpha(color, a));
            prev = cur;
            prevA = a;
        }
        q.submit();
    }

    private static float poseScale() { return Math.max(0.05f, G == null ? 1f : Math.abs(G.pose().m00())); }

    /** The bright edge of a glass box: light from the top left, so the rim shines there and at the bottom right. */
    public static void glassRim(float x, float y, float w, float h, float r, float t, float strength) {
        r = Math.max(0.01f, Math.min(r, Math.min(w, h) / 2f));
        int seg = 12;
        Quads q = new Quads();
        float px = 0, py = 0, ox = 0, oy = 0;
        int pc = 0;
        for (int k = 0; k <= 4 * (seg + 1); k++) {
            int c = (k / (seg + 1)) % 4, i = k % (seg + 1);
            float mx = c == 0 || c == 1 ? x + w - r : x + r, my = c == 0 || c == 3 ? y + r : y + h - r;
            double an = Math.toRadians(-90 + c * 90 + 90.0 * i / seg);
            float cs = (float) Math.cos(an), sn = (float) Math.sin(an);
            float shine = Math.abs(cs * -0.55f + sn * -0.83f);
            int col = ((int) (255 * strength * (0.22f + 0.78f * shine * shine * shine)) << 24) | 0xFFFFFF;
            float nx = mx + cs * (r - t), ny = my + sn * (r - t), ex = mx + cs * r, ey = my + sn * r;
            if (k > 0) q.quad(px, py, pc & 0xFFFFFF, ox, oy, pc, ex, ey, col, nx, ny, col & 0xFFFFFF);
            px = nx; py = ny; ox = ex; oy = ey; pc = col;
        }
        q.submit();
    }

    /** Any four-cornered shape (corners in order). */
    public static void quad(float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4, int color) {
        if (!visible(color)) return;
        Quads q = new Quads();
        q.quad(x1, y1, color, x2, y2, color, x3, y3, color, x4, y4, color);
        q.submit();
    }

    public static void outline(float x, float y, float w, float h, float t, int color) {
        rect(x, y, w, t, color);
        rect(x, y + h - t, w, t, color);
        rect(x, y, t, h, color);
        rect(x + w - t, y, t, h, color);
    }

    /** Arc stroke centred on (cx, cy). Angles in degrees, 0 = east, counter-clockwise on screen. */
    public static void arc(float cx, float cy, float r, float thickness, float startDeg, float sweepDeg, int color) {
        if (!visible(color)) return;
        int seg = 32;
        float ri = r - thickness / 2f, ro = r + thickness / 2f;
        Quads q = new Quads();
        float pox = 0, poy = 0, pix = 0, piy = 0;
        for (int i = 0; i <= seg; i++) {
            double a = Math.toRadians(startDeg + sweepDeg * i / seg);
            float c = (float) Math.cos(a), s = (float) -Math.sin(a);
            float ox = cx + c * ro, oy = cy + s * ro, ix = cx + c * ri, iy = cy + s * ri;
            if (i > 0) q.quad(pox, poy, color, pix, piy, color, ix, iy, color, ox, oy, color);
            pox = ox; poy = oy; pix = ix; piy = iy;
        }
        q.submit();
    }

    public static void cornerMasks(float x, float y, float w, float h, float r, int color) {
        if (!visible(color)) return;
        float[][] c = {{x, y, x + r, y + r, 180}, {x + w, y, x + w - r, y + r, 270},
                {x + w, y + h, x + w - r, y + h - r, 0}, {x, y + h, x + r, y + h - r, 90}};
        Quads q = new Quads();
        for (float[] k : c) {
            float px = 0, py = 0;
            for (int i = 0; i <= 8; i++) {
                double a = Math.toRadians(k[4] + 90.0 * i / 8);
                float nx = k[2] + (float) Math.cos(a) * r, ny = k[3] + (float) Math.sin(a) * r;
                if (i > 0) q.tri(k[0], k[1], px, py, nx, ny, color);
                px = nx; py = ny;
            }
        }
        q.submit();
    }

    public static void triangle(float x1, float y1, float x2, float y2, float x3, float y3, int color) {
        if (!visible(color)) return;
        Quads q = new Quads();
        q.tri(x1, y1, x2, y2, x3, y3, color);
        q.submit();
    }

    public static void circle(float cx, float cy, float r, int color) { roundedRect(cx - r, cy - r, r * 2, r * 2, r, color); }

    private static final java.util.Map<String, Identifier> ICONS = new java.util.HashMap<>();

    /** A white line icon from textures/gui/icons (a missing one falls back to the Sun mark), tinted with {@code color}. */
    public static void icon(String key, float x, float y, float size, int color) {
        GuiGraphicsExtractor g = G;
        if (g == null || !visible(color)) return;
        Identifier id = ICONS.computeIfAbsent(key, k -> {
            Identifier i = Identifier.fromNamespaceAndPath("sunclient", "textures/gui/icons/" + k + ".png");
            return Minecraft.getInstance().getResourceManager().getResource(i).isPresent() ? i
                    : Identifier.fromNamespaceAndPath("sunclient", "textures/gui/icons/solar.png");
        });
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(size / 64f, size / 64f);
        g.blit(net.minecraft.client.gui.GuiPipeline.TEXTURED, id, 0, 0, 0, 0, 64, 64, 64, 64, color);
        g.pose().popMatrix();
    }

    /** One framebuffer pixel in GUI units (for soft, one-pixel edges). */
    private static float pixel() { return (float) (1.0 / Math.max(1, Minecraft.getInstance().getWindow().getGuiScale())); }

    /** Disc with a radial gradient (centre to edge) and a one-pixel soft rim, so it stays round and crisp at any size. */
    public static void disc(float cx, float cy, float r, int centre, int edge) {
        if (r <= 0) return;
        float px = pixel(), f = px;
        int seg = Math.max(48, Math.min(180, (int) (r / px * 0.9f)));
        int clear = edge & 0x00FFFFFF;
        Quads q = new Quads();
        float ax = cx + r, ay = cy, ox = cx + r + f, oy = cy;
        for (int i = 1; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float c = (float) Math.cos(a), sn = (float) Math.sin(a);
            float bx = cx + c * r, by = cy + sn * r, mx = cx + c * (r + f), my = cy + sn * (r + f);
            q.quad(cx, cy, centre, ax, ay, edge, bx, by, edge, bx, by, edge);
            q.quad(ax, ay, edge, ox, oy, clear, mx, my, clear, bx, by, edge);
            ax = bx; ay = by; ox = mx; oy = my;
        }
        q.submit();
    }

    /** Ring between radii r0 and r1, colour c0 on the inside fading to c1 on the outside (glows, halos). */
    public static void ring(float cx, float cy, float r0, float r1, int c0, int c1) {
        if (r1 <= r0) return;
        int seg = Math.max(48, Math.min(180, (int) (r1 / pixel() * 0.9f)));
        Quads q = new Quads();
        float ix = cx + r0, iy = cy, ox = cx + r1, oy = cy;
        for (int i = 1; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float c = (float) Math.cos(a), sn = (float) Math.sin(a);
            float nx = cx + c * r0, ny = cy + sn * r0, mx = cx + c * r1, my = cy + sn * r1;
            q.quad(ix, iy, c0, ox, oy, c1, mx, my, c1, nx, ny, c0);
            ix = nx; iy = ny; ox = mx; oy = my;
        }
        q.submit();
    }

    /** Stroked line through the points {x0, y0, x1, y1, ...} with soft one-pixel edges, in one draw call. */
    public static void poly(float[] v, boolean closed, float t, int color) {
        int n = v.length / 2;
        if (n < 2) return;
        float f = pixel() / Math.max(0.05f, G == null ? 1f : Math.abs(G.pose().m00())) * 0.75f, h = Math.max(f * 0.3f, t / 2f - f * 0.4f), o = h + f;
        int clear = color & 0x00FFFFFF;
        // one normal per point (mitred), so translucent strokes never overlap themselves
        float[] nx = new float[n], ny = new float[n];
        for (int i = 0; i < n; i++) {
            int a = i == 0 ? (closed ? n - 1 : 0) : i - 1, b = i == n - 1 ? (closed ? 0 : n - 1) : i + 1;
            float[] d1 = dir(v, a, i), d2 = dir(v, i, b);
            if (d1 == null) d1 = d2;
            if (d2 == null) d2 = d1;
            if (d1 == null) return;
            float mx = -(d1[1] + d2[1]), my = d1[0] + d2[0], len = (float) Math.sqrt(mx * mx + my * my);
            if (len < 0.05f) { mx = -d1[1]; my = d1[0]; len = 1; }
            mx /= len; my /= len;
            float k = 1f / Math.max(0.5f, mx * -d1[1] + my * d1[0]);
            nx[i] = mx * k; ny[i] = my * k;
        }
        Quads q = new Quads();
        for (int i = 0; i < (closed ? n : n - 1); i++) {
            int j = (i + 1) % n;
            strip(q, v, nx, ny, i, j, -h, h, color, color);
            strip(q, v, nx, ny, i, j, h, o, color, clear);
            strip(q, v, nx, ny, i, j, -o, -h, clear, color);
        }
        q.submit();
    }

    private static float[] dir(float[] v, int a, int b) {
        float x = v[b * 2] - v[a * 2], y = v[b * 2 + 1] - v[a * 2 + 1], l = (float) Math.sqrt(x * x + y * y);
        return l < 1e-5f ? null : new float[]{x / l, y / l};
    }

    private static void strip(Quads q, float[] v, float[] nx, float[] ny, int i, int j, float a, float b, int ca, int cb) {
        float ax = v[i * 2] + nx[i] * a, ay = v[i * 2 + 1] + ny[i] * a, bx = v[i * 2] + nx[i] * b, by = v[i * 2 + 1] + ny[i] * b;
        float cx = v[j * 2] + nx[j] * b, cy = v[j * 2 + 1] + ny[j] * b, dx = v[j * 2] + nx[j] * a, dy = v[j * 2 + 1] + ny[j] * a;
        q.quad(ax, ay, ca, bx, by, cb, cx, cy, cb, dx, dy, ca);
    }

    /** Border of a rounded rectangle, {@code t} thick, centred on its edge. */
    public static void roundedOutline(float x, float y, float w, float h, float r, float t, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0.01f, Math.min(r, Math.min(w, h) / 2f));
        int seg = r < 1 ? 2 : r < 8 ? 6 : 12;
        float[] v = new float[(seg + 1) * 8];
        float[][] m = {{x + w - r, y + r}, {x + w - r, y + h - r}, {x + r, y + h - r}, {x + r, y + r}};
        int k = 0;
        for (int c = 0; c < 4; c++) {
            for (int i = 0; i <= seg; i++) {
                double a = Math.toRadians(-90 + c * 90 + 90.0 * i / seg);
                v[k++] = m[c][0] + (float) Math.cos(a) * r;
                v[k++] = m[c][1] + (float) Math.sin(a) * r;
            }
        }
        poly(v, true, t, color);
    }

    /** Triangle with a colour per corner. */
    public static void triangle(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
        Quads q = new Quads();
        q.quad(x1, y1, c1, x2, y2, c2, x3, y3, c3, x3, y3, c3);
        q.submit();
    }

    public static void gradient(float x, float y, float w, float h, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        Quads q = new Quads();
        q.quad(x, y, top, x, y + h, bottom, x + w, y + h, bottom, x + w, y, top);
        q.submit();
    }

    public static void hGradient(float x, float y, float w, float h, int left, int right) {
        if (w <= 0 || h <= 0) return;
        Quads q = new Quads();
        q.quad(x, y, left, x, y + h, left, x + w, y + h, right, x + w, y, right);
        q.submit();
    }

    public static void ringSegment(float cx, float cy, float r0, float r1, float a0, float a1, int inner, int outer) {
        int steps = Math.max(6, (int) (Math.abs(a1 - a0) / 3));
        Quads q = new Quads();
        float pox = 0, poy = 0, pix = 0, piy = 0;
        for (int i = 0; i <= steps; i++) {
            double a = Math.toRadians(a0 + (a1 - a0) * i / steps);
            float c = (float) Math.cos(a), sn = (float) Math.sin(a);
            float ox = cx + c * r1, oy = cy + sn * r1, ix = cx + c * r0, iy = cy + sn * r0;
            if (i > 0) q.quad(pox, poy, outer, pix, piy, inner, ix, iy, inner, ox, oy, outer);
            pox = ox; poy = oy; pix = ix; piy = iy;
        }
        q.submit();
    }

    /** The top half of a disc (a sun on the horizon), flat edge at cy. */
    public static void halfDisc(float cx, float cy, float r, int color) {
        if (!visible(color)) return;
        Quads q = new Quads();
        float px = cx - r, py = cy;
        for (int i = 1; i <= 24; i++) {
            double a = Math.PI + Math.PI * i / 24.0;
            float nx = cx + (float) Math.cos(a) * r, ny = cy + (float) Math.sin(a) * r;
            q.tri(cx, cy, px, py, nx, ny, color);
            px = nx; py = ny;
        }
        q.submit();
    }

    /** A Horizon beam: a thin glowing line (fades out at both ends) centred on y. */
    public static void beam(float x, float y, float w, int color) {
        int a = (color >>> 24) & 0xFF;
        for (int i = 3; i >= 1; i--) roundedRect(x + w * 0.04f, y - i * 0.9f, w * 0.92f, i * 1.8f, i * 0.9f, withAlpha(color, 0.10f / i * a / 255f * 3));
        int segs = 24;
        for (int k = 0; k < segs; k++) {
            float t0 = k / (float) segs, mid = Math.abs(t0 + 0.5f / segs - 0.5f) * 2;
            rect(x + w * t0, y - 0.35f, w / segs + 0.2f, 0.7f, withAlpha(color, Math.max(0f, 1f - mid * mid)));
        }
    }

    // ------------------------------------------------------------------ colours, text, clipping

    public static int lerpColor(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return ((int) (aa + (ba - aa) * t) << 24) | ((int) (ar + (br - ar) * t) << 16)
                | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    public static int withAlpha(int color, float alpha) {
        return (Math.round(((color >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, alpha))) << 24) | (color & 0xFFFFFF);
    }

    /** Minecraft's pixel font. */
    public static void text(String s, float x, float y, int color) {
        if (G == null) return;
        G.pose().pushMatrix();
        G.pose().translate(x, y);
        G.text(Minecraft.getInstance().font, s, 0, 0, color, false);
        G.pose().popMatrix();
    }

    public static void textCentered(String s, float cx, float y, int color) { text(s, cx - width(s) / 2f, y, color); }

    public static void textScaled(String s, float x, float y, float scale, int color, boolean shadow) {
        if (G == null) return;
        G.pose().pushMatrix();
        G.pose().translate(x, y);
        G.pose().scale(scale, scale);
        G.text(Minecraft.getInstance().font, s, 0, 0, color, shadow);
        G.pose().popMatrix();
    }

    public static int width(String s) { return Minecraft.getInstance().font.width(s); }

    /**
     * Screen points per GUI unit right now (GUI scale over the Retina pixel density). Things that should keep one
     * physical size at any GUI scale (Solar Mods, the sun) are drawn at a fixed number of points per layout unit.
     */
    public static float pointsPerUnit() {
        com.mojang.blaze3d.platform.Window w = Minecraft.getInstance().getWindow();
        double density = w.getScreenWidth() > 0 ? (double) w.getWidth() / w.getScreenWidth() : 1;
        return (float) Math.max(0.25, w.getGuiScale() / Math.max(1, density));
    }

    private static int scissors;

    /** Clip drawing to a rectangle in GUI coordinates (nests). */
    public static void scissor(float x, float y, float w, float h) {
        if (G == null) return;
        G.enableScissor((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(x + w), (int) Math.ceil(y + h));
        scissors++;
    }

    public static void endScissor() {
        if (G == null || scissors == 0) return;
        G.disableScissor();
        scissors--;
    }

    /** Ends any clipping left open (start of each frame). */
    public static void resetScissor() {
        while (scissors > 0) endScissor();
    }

    public static boolean inside(int mx, int my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    public static float approach(float current, float target, float speed) {
        return current + (target - current) * speed;
    }

    /** Pose helpers (GlStateManager.pushMatrix/translate/scale on 1.8.9). */
    public static void push() { if (G != null) G.pose().pushMatrix(); }
    public static void pop() { if (G != null) G.pose().popMatrix(); }
    public static void translate(float x, float y) { if (G != null) G.pose().translate(x, y); }
    public static void scale(float x, float y) { if (G != null) G.pose().scale(x, y); }
    public static void rotate(float degrees) { if (G != null) G.pose().rotate((float) Math.toRadians(degrees)); }
}
