package com.sunclient.ui;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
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

    /** The GuiGraphicsExtractor of the frame being drawn (set by VortexScreen / the HUD before drawing). */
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
        @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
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

    private static boolean visible(int c) { return (c >>> 24) != 0; }

    // ------------------------------------------------------------------ shapes

    public static void rect(float x, float y, float w, float h, int color) {
        if (w <= 0 || h <= 0 || !visible(color)) return;
        Quads q = new Quads();
        q.quad(x, y, color, x, y + h, color, x + w, y + h, color, x + w, y, color);
        q.submit();
    }

    public static void roundedRect(float x, float y, float w, float h, float r, int color) {
        if (w <= 0 || h <= 0 || !visible(color)) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
        if (r < 0.3f) { rect(x, y, w, h, color); return; }
        float[][] centers = {{x + w - r, y + h - r}, {x + w - r, y + r}, {x + r, y + r}, {x + r, y + h - r}};
        int seg = r < 1.5f ? 3 : r < 4 ? 5 : 8;
        float cx = x + w / 2f, cy = y + h / 2f;
        Quads q = new Quads();
        float px = 0, py = 0;
        boolean first = true;
        for (int c = 0; c < 4; c++) {
            double start = Math.toRadians(90 - c * 90);
            for (int i = 0; i <= seg; i++) {
                double a = start - (Math.PI / 2) * i / seg;
                float nx = centers[c][0] + (float) Math.cos(a) * r, ny = centers[c][1] + (float) Math.sin(a) * r;
                if (!first) q.tri(cx, cy, px, py, nx, ny, color);
                px = nx; py = ny; first = false;
            }
        }
        q.tri(cx, cy, px, py, centers[0][0], centers[0][1] + r, color);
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

    public static void circle(float cx, float cy, float r, int color) {
        if (!visible(color) || r <= 0) return;
        int seg = r < 2 ? 12 : r < 6 ? 20 : 32;
        Quads q = new Quads();
        float px = cx + r, py = cy;
        for (int i = 1; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float nx = cx + (float) Math.cos(a) * r, ny = cy + (float) Math.sin(a) * r;
            q.tri(cx, cy, px, py, nx, ny, color);
            px = nx; py = ny;
        }
        q.submit();
    }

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
        g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0, 0, 64, 64, 64, 64, color);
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
