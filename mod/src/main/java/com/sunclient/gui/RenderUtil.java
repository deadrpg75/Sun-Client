package com.sunclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

/** Flat UI drawing helpers: rounded rectangles, gradients, circles, scissor. */
public final class RenderUtil {
    public static final int ACCENT = 0xFFC8714B;
    public static final int ACCENT_2 = 0xFF7FA6B8;
    public static final int PANEL = 0xF21E2C38;
    public static final int CARD = 0xFF2A3B4A;
    public static final int CARD_HOVER = 0xFF34485A;
    public static final int TEXT = 0xFFF2EFE8;
    public static final int MUTED = 0xFF93A1AD;
    public static final int GREEN = 0xFF7FB069;
    public static final int RED = 0xFFFF453A;

    private RenderUtil() {}

    private static void begin(int color) {
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        // also directly: OptiFine's font code toggles texturing behind GlStateManager's cache, which made the first
        // box after a text (Keystrokes' W and space bar) draw with the font texture on and come out invisible
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.color(((color >> 16) & 0xFF) / 255f, ((color >> 8) & 0xFF) / 255f,
                (color & 0xFF) / 255f, ((color >>> 24) & 0xFF) / 255f);
    }

    private static void end() {
        GlStateManager.enableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    public static void rect(float x, float y, float w, float h, int color) {
        roundedRect(x, y, w, h, 0, color);
    }

    /** Rounded rectangle with a soft one-pixel edge. */
    public static void roundedRect(float x, float y, float w, float h, float r, int color) {
        if (w <= 0 || h <= 0 || (color >>> 24) == 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2f));
        if (r < 0.3f) { flat(x, y, w, h, color); return; }
        float f = Math.min(pixel() / clipScale, Math.min(w, h) / 2f), in = f / 2f;
        int seg = r < 1.5f ? 3 : r < 8 ? 6 : 12, clear = color & 0x00FFFFFF;
        WorldRenderer wr = smoothBegin();
        float cx = x + w / 2f, cy = y + h / 2f, px = 0, py = 0, ox = 0, oy = 0;
        for (int k = 0; k <= 4 * (seg + 1); k++) {
            int c = (k / (seg + 1)) % 4, i = k % (seg + 1);
            float mx = c == 0 || c == 1 ? x + w - r : x + r, my = c == 0 || c == 3 ? y + r : y + h - r;
            double an = Math.toRadians(-90 + c * 90 + 90.0 * i / seg);
            float cs = (float) Math.cos(an), sn = (float) Math.sin(an);
            float nx = mx + cs * (r - in), ny = my + sn * (r - in), ex = mx + cs * (r + in), ey = my + sn * (r + in);
            if (k > 0) {
                vtx(wr, cx, cy, color); vtx(wr, px, py, color); vtx(wr, nx, ny, color);
                vtx(wr, px, py, color); vtx(wr, ox, oy, clear); vtx(wr, ex, ey, clear);
                vtx(wr, px, py, color); vtx(wr, ex, ey, clear); vtx(wr, nx, ny, color);
            }
            px = nx; py = ny; ox = ex; oy = ey;
        }
        smoothEnd();
    }

    private static void flat(float x, float y, float w, float h, int color) {
        begin(color);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);
        wr.pos(x, y + h, 0).endVertex();
        wr.pos(x + w, y + h, 0).endVertex();
        wr.pos(x + w, y, 0).endVertex();
        wr.pos(x, y, 0).endVertex();
        tess.draw();
        end();
    }

    public static void outline(float x, float y, float w, float h, float t, int color) {
        rect(x, y, w, t, color);
        rect(x, y + h - t, w, t, color);
        rect(x, y, t, h, color);
        rect(x + w - t, y, t, h, color);
    }

    /** Arc stroke centred on (cx, cy). Angles in degrees, 0 = east, counter-clockwise on screen. */
    public static void arc(float cx, float cy, float r, float thickness, float startDeg, float sweepDeg, int color) {
        begin(color);
        GlStateManager.disableCull();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION);
        int seg = 32;
        float ri = r - thickness / 2f, ro = r + thickness / 2f;
        for (int i = 0; i <= seg; i++) {
            double a = Math.toRadians(startDeg + sweepDeg * i / seg);
            double c = Math.cos(a), s = -Math.sin(a);
            wr.pos(cx + c * ro, cy + s * ro, 0).endVertex();
            wr.pos(cx + c * ri, cy + s * ri, 0).endVertex();
        }
        tess.draw();
        GlStateManager.enableCull();
        end();
    }

    /**
     * Fills the four outside corners of a rounded rectangle with {@code color}, so a square image drawn
     * inside (x, y, w, h) looks rounded when the colour matches whatever surrounds it.
     */
    public static void cornerMasks(float x, float y, float w, float h, float r, int color) {
        begin(color);
        GlStateManager.disableCull();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        // corner point, arc centre, start angle
        float[][] c = {{x, y, x + r, y + r, 180}, {x + w, y, x + w - r, y + r, 270},
                {x + w, y + h, x + w - r, y + h - r, 0}, {x, y + h, x + r, y + h - r, 90}};
        for (float[] k : c) {
            wr.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION);
            wr.pos(k[0], k[1], 0).endVertex();
            for (int i = 0; i <= 8; i++) {
                double a = Math.toRadians(k[4] + 90.0 * i / 8);
                wr.pos(k[2] + Math.cos(a) * r, k[3] + Math.sin(a) * r, 0).endVertex();
            }
            tess.draw();
        }
        GlStateManager.enableCull();
        end();
    }

    public static void triangle(float x1, float y1, float x2, float y2, float x3, float y3, int color) {
        begin(color);
        GlStateManager.disableCull();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION);
        wr.pos(x1, y1, 0).endVertex();
        wr.pos(x2, y2, 0).endVertex();
        wr.pos(x3, y3, 0).endVertex();
        tess.draw();
        GlStateManager.enableCull();
        end();
    }

    public static void circle(float cx, float cy, float r, int color) { roundedRect(cx - r, cy - r, r * 2, r * 2, r, color); }

    /** One framebuffer pixel in GUI units (for soft, one-pixel edges). */
    private static float pixel() {
        Minecraft mc = Minecraft.getMinecraft();
        int key = mc.displayWidth * 31 + mc.displayHeight * 7 + mc.gameSettings.guiScale;
        if (key != pixelKey) { pixelKey = key; pixelSize = 1f / Math.max(1, new ScaledResolution(mc).getScaleFactor()); }
        return pixelSize;
    }
    private static int pixelKey = Integer.MIN_VALUE;
    private static float pixelSize = 1f;

    private static WorldRenderer smoothBegin() {
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.shadeModel(GL11.GL_SMOOTH); GL11.glShadeModel(GL11.GL_SMOOTH);
        WorldRenderer wr = Tessellator.getInstance().getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
        return wr;
    }

    private static void smoothEnd() {
        Tessellator.getInstance().draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        end();
    }

    private static void vtx(WorldRenderer wr, float x, float y, int c) { color(wr.pos(x, y, 0), c).endVertex(); }

    /** Disc with a radial gradient (centre to edge) and a one-pixel soft rim, so it stays round and crisp at any size. */
    public static void disc(float cx, float cy, float r, int centre, int edge) {
        if (r <= 0) return;
        float f = pixel();
        int seg = Math.max(48, Math.min(180, (int) (r / f * 0.9f)));
        int clear = edge & 0x00FFFFFF;
        WorldRenderer wr = smoothBegin();
        float ax = cx + r, ay = cy, ox = cx + r + f, oy = cy;
        for (int i = 1; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float c = (float) Math.cos(a), sn = (float) Math.sin(a);
            float bx = cx + c * r, by = cy + sn * r, mx = cx + c * (r + f), my = cy + sn * (r + f);
            vtx(wr, cx, cy, centre); vtx(wr, ax, ay, edge); vtx(wr, bx, by, edge);
            vtx(wr, ax, ay, edge); vtx(wr, ox, oy, clear); vtx(wr, mx, my, clear);
            vtx(wr, ax, ay, edge); vtx(wr, mx, my, clear); vtx(wr, bx, by, edge);
            ax = bx; ay = by; ox = mx; oy = my;
        }
        smoothEnd();
    }

    /** Ring between radii r0 and r1, colour c0 on the inside fading to c1 on the outside (glows, halos). */
    public static void ring(float cx, float cy, float r0, float r1, int c0, int c1) {
        if (r1 <= r0) return;
        int seg = Math.max(48, Math.min(180, (int) (r1 / pixel() * 0.9f)));
        WorldRenderer wr = smoothBegin();
        float ix = cx + r0, iy = cy, ox = cx + r1, oy = cy;
        for (int i = 1; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float c = (float) Math.cos(a), sn = (float) Math.sin(a);
            float nx = cx + c * r0, ny = cy + sn * r0, mx = cx + c * r1, my = cy + sn * r1;
            vtx(wr, ix, iy, c0); vtx(wr, ox, oy, c1); vtx(wr, mx, my, c1);
            vtx(wr, ix, iy, c0); vtx(wr, mx, my, c1); vtx(wr, nx, ny, c0);
            ix = nx; iy = ny; ox = mx; oy = my;
        }
        smoothEnd();
    }

    /** Stroked line through the points {x0, y0, x1, y1, ...} with soft one-pixel edges, in one draw call. */
    public static void poly(float[] v, boolean closed, float t, int color) {
        int n = v.length / 2;
        if (n < 2) return;
        float f = pixel() / clipScale * 0.75f, h = Math.max(f * 0.3f, t / 2f - f * 0.4f), o = h + f;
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
        WorldRenderer wr = smoothBegin();
        for (int i = 0; i < (closed ? n : n - 1); i++) {
            int j = (i + 1) % n;
            strip(wr, v, nx, ny, i, j, -h, h, color, color);
            strip(wr, v, nx, ny, i, j, h, o, color, clear);
            strip(wr, v, nx, ny, i, j, -o, -h, clear, color);
        }
        smoothEnd();
    }

    private static float[] dir(float[] v, int a, int b) {
        float x = v[b * 2] - v[a * 2], y = v[b * 2 + 1] - v[a * 2 + 1], l = (float) Math.sqrt(x * x + y * y);
        return l < 1e-5f ? null : new float[]{x / l, y / l};
    }

    private static void strip(WorldRenderer wr, float[] v, float[] nx, float[] ny, int i, int j, float a, float b, int ca, int cb) {
        float ax = v[i * 2] + nx[i] * a, ay = v[i * 2 + 1] + ny[i] * a, bx = v[i * 2] + nx[i] * b, by = v[i * 2 + 1] + ny[i] * b;
        float cx = v[j * 2] + nx[j] * b, cy = v[j * 2 + 1] + ny[j] * b, dx = v[j * 2] + nx[j] * a, dy = v[j * 2 + 1] + ny[j] * a;
        vtx(wr, ax, ay, ca); vtx(wr, bx, by, cb); vtx(wr, cx, cy, cb);
        vtx(wr, ax, ay, ca); vtx(wr, cx, cy, cb); vtx(wr, dx, dy, ca);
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
        WorldRenderer wr = smoothBegin();
        vtx(wr, x1, y1, c1); vtx(wr, x2, y2, c2); vtx(wr, x3, y3, c3);
        smoothEnd();
    }

    /** Vertical gradient. */
    public static void gradient(float x, float y, float w, float h, int top, int bottom) {
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.shadeModel(GL11.GL_SMOOTH); GL11.glShadeModel(GL11.GL_SMOOTH);   // direct too: the cache can be stale (OptiFine)
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        color(wr.pos(x, y + h, 0), bottom).endVertex();
        color(wr.pos(x + w, y + h, 0), bottom).endVertex();
        color(wr.pos(x + w, y, 0), top).endVertex();
        color(wr.pos(x, y, 0), top).endVertex();
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        end();
    }

    /** Left-to-right gradient. */
    public static void hGradient(float x, float y, float w, float h, int left, int right) {
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GlStateManager.disableAlpha();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.shadeModel(GL11.GL_SMOOTH); GL11.glShadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        color(wr.pos(x, y + h, 0), left).endVertex();
        color(wr.pos(x + w, y + h, 0), right).endVertex();
        color(wr.pos(x + w, y, 0), right).endVertex();
        color(wr.pos(x, y, 0), left).endVertex();
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        end();
    }

    /** A piece of a ring between radii r0 and r1, from angle a0 to a1 (degrees, 0 = right, clockwise on screen). */
    public static void ringSegment(float cx, float cy, float r0, float r1, float a0, float a1, int inner, int outer) {
        GlStateManager.enableBlend();
        GlStateManager.disableTexture2D();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.shadeModel(GL11.GL_SMOOTH); GL11.glShadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
        int steps = Math.max(6, (int) (Math.abs(a1 - a0) / 3));
        for (int i = 0; i <= steps; i++) {
            double a = Math.toRadians(a0 + (a1 - a0) * i / steps);
            float c = (float) Math.cos(a), sn = (float) Math.sin(a);
            color(wr.pos(cx + c * r1, cy + sn * r1, 0), outer).endVertex();
            color(wr.pos(cx + c * r0, cy + sn * r0, 0), inner).endVertex();
        }
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        end();
    }

    private static WorldRenderer color(WorldRenderer wr, int c) {
        return wr.color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF);
    }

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

    public static void text(String s, float x, float y, int color) {
        Minecraft.getMinecraft().fontRendererObj.drawString(s, x, y, color, false);
    }

    public static void textCentered(String s, float cx, float y, int color) {
        FontRenderer f = Minecraft.getMinecraft().fontRendererObj;
        f.drawString(s, cx - f.getStringWidth(s) / 2f, y, color, false);
    }

    public static void textScaled(String s, float x, float y, float scale, int color, boolean shadow) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(scale, scale, 1f);
        Minecraft.getMinecraft().fontRendererObj.drawString(s, 0, 0, color, shadow);
        GlStateManager.popMatrix();
    }

    public static int width(String s) { return Minecraft.getMinecraft().fontRendererObj.getStringWidth(s); }

    /** Clip drawing to a rectangle given in GUI (scaled) coordinates. */
    // a panel screen draws translated and scaled (SunScreen panel mode): clip rectangles follow it
    private static float clipX, clipY, clipScale = 1f;

    public static void clipTransform(float x, float y, float scale) { clipX = x; clipY = y; clipScale = scale; }

    static float clipX() { return clipX; }
    static float clipY() { return clipY; }
    static float clipScale() { return clipScale; }

    public static void scissor(float x, float y, float w, float h) {
        Minecraft mc = Minecraft.getMinecraft();
        int sf = new ScaledResolution(mc).getScaleFactor();
        x = clipX + x * clipScale; y = clipY + y * clipScale; w *= clipScale; h *= clipScale;
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor((int) (x * sf), (int) (mc.displayHeight - (y + h) * sf), (int) (w * sf), (int) (h * sf));
    }

    /**
     * Screen points per GUI unit right now (GUI scale over the Retina pixel density). Solar Mods and the sun keep one
     * physical size whatever the GUI scale by drawing at a fixed number of points per layout unit.
     */
    public static float pointsPerUnit() {
        int sf = new ScaledResolution(Minecraft.getMinecraft()).getScaleFactor();
        return Math.max(0.25f, sf / Math.max(1f, com.sunclient.util.Retina.scale()));
    }

    public static void endScissor() { GL11.glDisable(GL11.GL_SCISSOR_TEST); }

    public static boolean inside(int mx, int my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** The top half of a disc (a sun on the horizon), flat edge at cy. */
    public static void halfDisc(float cx, float cy, float r, int color) {
        begin(color);
        GlStateManager.disableCull();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_TRIANGLE_FAN, DefaultVertexFormats.POSITION);
        wr.pos(cx, cy, 0).endVertex();
        for (int i = 0; i <= 24; i++) {
            double a = Math.PI + Math.PI * i / 24.0;
            wr.pos(cx + Math.cos(a) * r, cy + Math.sin(a) * r, 0).endVertex();
        }
        tess.draw();
        GlStateManager.enableCull();
        end();
    }

    /** A Horizon beam: a thin glowing line (fades out at both ends) centred on y. */
    public static void beam(float x, float y, float w, int color) {
        int a = (color >>> 24) & 0xFF;
        for (int i = 3; i >= 1; i--) roundedRect(x + w * 0.04f, y - i * 0.9f, w * 0.92f, i * 1.8f, i * 0.9f, withAlpha(color, 0.10f / i * a / 255f * 3));
        // brighter centre, fading towards the ends
        int segs = 24;
        for (int k = 0; k < segs; k++) {
            float t0 = k / (float) segs, mid = Math.abs(t0 + 0.5f / segs - 0.5f) * 2;
            rect(x + w * t0, y - 0.35f, w / segs + 0.2f, 0.7f, withAlpha(color, Math.max(0f, 1f - mid * mid)));
        }
    }

    private static final java.util.Map<String, net.minecraft.util.ResourceLocation> ICONS = new java.util.HashMap<String, net.minecraft.util.ResourceLocation>();

    /** A white Solar icon (textures/gui/icons/<key>.png, 64 px), tinted with color, size x size GUI units. */
    public static void icon(String key, float x, float y, float size, int color) {
        net.minecraft.util.ResourceLocation id = ICONS.get(key);
        if (id == null) {
            id = new net.minecraft.util.ResourceLocation("sun", "textures/gui/icons/" + key + ".png");
            try { Minecraft.getMinecraft().getResourceManager().getResource(id); }
            catch (Exception e) { id = new net.minecraft.util.ResourceLocation("sun", "textures/gui/icons/solar.png"); }
            ICONS.put(key, id);
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(id);
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.color(((color >> 16) & 0xFF) / 255f, ((color >> 8) & 0xFF) / 255f, (color & 0xFF) / 255f, ((color >>> 24) & 0xFF) / 255f);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + size, 0).tex(0, 1).endVertex();
        wr.pos(x + size, y + size, 0).tex(1, 1).endVertex();
        wr.pos(x + size, y, 0).tex(1, 0).endVertex();
        wr.pos(x, y, 0).tex(0, 0).endVertex();
        tess.draw();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    /** Smooth 0..1 easing used for open/hover animations. */
    public static float approach(float current, float target, float speed) {
        return current + (target - current) * speed;
    }

    public static void push() { GlStateManager.pushMatrix(); }
    public static void pop() { GlStateManager.popMatrix(); }
    public static void translate(float x, float y) { GlStateManager.translate(x, y, 0); }
    public static void rotate(float degrees) { GlStateManager.rotate(degrees, 0, 0, 1); }
    public static void scale(float x, float y) { GlStateManager.scale(x, y, 1f); }
}
