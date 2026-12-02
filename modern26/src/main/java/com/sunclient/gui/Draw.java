package com.sunclient.gui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/**
 * Sun Client's drawing kit for GuiGraphicsExtractor. Rounded panels and soft shadows are drawn from generated nine-slice
 * textures made at the window's real pixel size, so corners stay smooth (anti-aliased) at every GUI scale, and a
 * panel costs 9 quads no matter how big it is.
 */
public final class Draw {
    private Draw() {}

    private static final class Nine {
        final Identifier id;
        final int corner;          // corner size in texture pixels (radius + feather)
        final int size;            // texture size: 2 * corner + 1
        Nine(Identifier id, int corner) { this.id = id; this.corner = corner; this.size = corner * 2 + 1; }
    }

    private static final Map<Long, Nine> CACHE = new HashMap<>();

    /** The GUI scale in real pixels per GUI unit (1 on a plain 1x window at scale 1). */
    public static int scale() {
        return Math.max(1, (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale()));
    }

    /** A rounded rectangle in GUI units; radius in GUI units. */
    public static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int argb) {
        if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
        radius = Math.max(0, Math.min(radius, Math.min(w, h) / 2));
        if (radius == 0) { g.fill(x, y, x + w, y + h, argb); return; }
        nine(g, x, y, w, h, radius, 0, argb);
    }

    /** A soft shadow around a w x h rectangle: spread GUI units of feathered alpha outside it. */
    public static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int spread, int argb) {
        if ((argb >>> 24) == 0 || spread <= 0) return;
        nine(g, x - spread, y - spread, w + spread * 2, h + spread * 2, radius + spread, spread, argb);
    }

    /** A rounded outline 1 real pixel wide (drawn as a ring texture). */
    public static void outline(GuiGraphicsExtractor g, int x, int y, int w, int h, int radius, int argb) {
        if ((argb >>> 24) == 0) return;
        int s = scale();
        radius = Math.max(1, Math.min(radius, Math.min(w, h) / 2));
        Nine n = texture(radius * s, 0, true);
        drawNine(g, n, x, y, w, h, radius, argb);
    }

    private static void nine(GuiGraphicsExtractor g, int x, int y, int w, int h, int cornerGui, int featherGui, int argb) {
        int s = scale();
        cornerGui = Math.min(cornerGui, Math.min(w, h) / 2);
        if (cornerGui <= 0) { g.fill(x, y, x + w, y + h, argb); return; }
        Nine n = texture(cornerGui * s, Math.min(featherGui * s, cornerGui * s), false);
        drawNine(g, n, x, y, w, h, cornerGui, argb);
    }

    private static void drawNine(GuiGraphicsExtractor g, Nine n, int x, int y, int w, int h, int c, int argb) {
        int C = n.corner, S = n.size;
        int mw = w - c * 2, mh = h - c * 2;
        // corners (1:1 texels to real pixels)
        blit(g, n, x, y, c, c, 0, 0, C, C, argb);
        blit(g, n, x + w - c, y, c, c, C + 1, 0, C, C, argb);
        blit(g, n, x, y + h - c, c, c, 0, C + 1, C, C, argb);
        blit(g, n, x + w - c, y + h - c, c, c, C + 1, C + 1, C, C, argb);
        // edges: the middle texel row / column stretched
        if (mw > 0) {
            blit(g, n, x + c, y, mw, c, C, 0, 1, C, argb);
            blit(g, n, x + c, y + h - c, mw, c, C, C + 1, 1, C, argb);
        }
        if (mh > 0) {
            blit(g, n, x, y + c, c, mh, 0, C, C, 1, argb);
            blit(g, n, x + w - c, y + c, c, mh, C + 1, C, C, 1, argb);
        }
        if (mw > 0 && mh > 0) blit(g, n, x + c, y + c, mw, mh, C, C, 1, 1, argb);
    }

    private static void blit(GuiGraphicsExtractor g, Nine n, int x, int y, int w, int h, int u, int v, int rw, int rh, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, n.id, x, y, u, v, w, h, rw, rh, n.size, n.size, argb);
    }

    /**
     * White texture whose alpha is coverage of a rounded square with this corner radius (px), feathered by
     * {@code feather} px (0 = crisp anti-aliased edge), or a 1px ring when {@code ring}.
     */
    private static Nine texture(int radiusPx, int featherPx, boolean ring) {
        long key = ((long) radiusPx << 32) | ((long) featherPx << 1) | (ring ? 1 : 0);
        Nine n = CACHE.get(key);
        if (n != null) return n;
        int corner = Math.max(1, radiusPx);
        n = new Nine(Identifier.fromNamespaceAndPath("sunclient", "nine/" + radiusPx + "_" + featherPx + (ring ? "_r" : "")), corner);
        NativeImage img = new NativeImage(n.size, n.size, false);
        float r = radiusPx, f = featherPx;
        for (int py = 0; py < n.size; py++) {
            for (int px = 0; px < n.size; px++) {
                // distance from the pixel centre to the rounded square's edge (negative inside)
                float cx = Math.abs(px + 0.5f - n.size / 2f), cy = Math.abs(py + 0.5f - n.size / 2f);
                float qx = cx - (n.size / 2f - r), qy = cy - (n.size / 2f - r);
                float outside = (float) Math.sqrt(Math.max(qx, 0) * Math.max(qx, 0) + Math.max(qy, 0) * Math.max(qy, 0));
                float d = outside + Math.min(Math.max(qx, qy), 0) - r;
                float a;
                if (ring) a = clamp(1f - Math.abs(d + 0.5f));
                else if (f <= 0) a = clamp(0.5f - d);
                else {
                    float k = clamp(-d / f);               // 1 in the solid core, 0 at the outer edge
                    a = k * k * (3 - 2 * k);
                }
                int alpha = Math.round(clamp(a) * 255);
                img.setPixel(px, py, (alpha << 24) | 0xFFFFFF);
            }
        }
        Minecraft.getInstance().getTextureManager().register(n.id, new DynamicTexture(() -> "Sun Client panel", img));
        CACHE.put(key, n);
        return n;
    }

    private static float clamp(float v) { return v < 0 ? 0 : v > 1 ? 1 : v; }

    // ------------------------------------------------------------------ colours

    public static int alpha(int argb, float mul) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, mul)));
        return (a << 24) | (argb & 0xFFFFFF);
    }

    public static int withAlpha(int rgb, int a) { return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0xFFFFFF); }

    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    /** Rainbow colour cycling with time (offset in ms shifts it along). */
    public static int chroma(long offsetMs, int alpha) {
        float hue = ((System.currentTimeMillis() + offsetMs) % 4000L) / 4000f;
        int rgb = java.awt.Color.HSBtoRGB(hue, 0.55f, 1f) & 0xFFFFFF;
        return (alpha << 24) | rgb;
    }

    /** Vertical gradient (top to bottom). */
    public static void gradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int top, int bottom) {
        g.fillGradient(x, y, x + w, y + h, top, bottom);
    }

    /** Horizontal gradient, drawn as thin vertical strips. */
    public static void hgradient(GuiGraphicsExtractor g, int x, int y, int w, int h, int left, int right) {
        int steps = Math.max(1, Math.min(w, 48));
        for (int i = 0; i < steps; i++) {
            int x0 = x + w * i / steps, x1 = x + w * (i + 1) / steps;
            g.fill(x0, y, x1, y + h, mix(left, right, (i + 0.5f) / steps));
        }
    }
}
