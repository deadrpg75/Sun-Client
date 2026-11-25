package com.vortexclient.module.mods;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

/**
 * Skybeat's sky: a dome drawn over the vanilla sky (before the sun, moon and stars, so they stay
 * visible) and painted from four colours: the album's main colour fills the sky, the others form a
 * pattern across it (aurora curtains, nebula clouds, rays, waves, a swirl, or a plain gradient), and
 * everything fades into the tinted fog at the horizon. Brightness follows vanilla's day / night / rain.
 */
final class SkybeatSky {
    private static final int AZ = 96, EL = 40;
    private static final float EL_MIN = -12f, R = 50f;

    private final Skybeat mod;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final float[][] pos = new float[(AZ + 1) * (EL + 1)][];
    private final float[] azr = new float[(AZ + 1) * (EL + 1)], eln = new float[(AZ + 1) * (EL + 1)];
    private final int[] rgba = new int[(AZ + 1) * (EL + 1)];
    private float time;
    private long computedAt;                 // colours are recomputed at most 30 times a second

    SkybeatSky(Skybeat mod) {
        this.mod = mod;
        for (int j = 0; j <= EL; j++) {
            float el = EL_MIN + (90f - EL_MIN) * j / EL;
            double e = Math.toRadians(el);
            for (int i = 0; i <= AZ; i++) {
                double a = Math.PI * 2 * i / AZ;
                int k = j * (AZ + 1) + i;
                pos[k] = new float[]{(float) (Math.sin(a) * Math.cos(e) * R), (float) (Math.sin(e) * R),
                        (float) (-Math.cos(a) * Math.cos(e) * R)};
                azr[k] = (float) a;
                eln[k] = el / 90f;
            }
        }
    }

    void frame(float dt) {
        if (mod.motion.on()) time += dt;
    }

    void render(float partialTicks) {
        float tint = mod.tint();
        if (tint <= 0.003f || mc.theWorld == null || !mc.theWorld.provider.isSurfaceWorld()) return;
        long now = System.nanoTime();
        if (now - computedAt > 33_000_000L) {
            computedAt = now;
            compute(tint);
        }
        draw(partialTicks);
    }

    private void compute(float tint) {
        float light = Math.max(mod.lastLight, 0.09f);
        float[][] c = mod.colors;
        String style = mod.style.get();
        float[] w = new float[3];

        for (int k = 0; k < pos.length; k++) {
            float e = Math.max(0f, eln[k]);
            weights(style, azr[k], e, pos[k], w);
            float r = c[0][0], g = c[0][1], b = c[0][2];
            for (int i = 0; i < 3; i++) {
                float t = Math.min(1f, w[i]);
                r += (c[i + 1][0] - r) * t;
                g += (c[i + 1][1] - g) * t;
                b += (c[i + 1][2] - b) * t;
            }
            float dark = 1f - 0.16f * e * e;                   // a little deeper toward the zenith
            float hb = 0.85f * smooth(0.24f, 0f, eln[k]);      // melt into the fog at the horizon
            r = (r * dark + (mod.horizon[0] - r * dark) * hb) * light;
            g = (g * dark + (mod.horizon[1] - g * dark) * hb) * light;
            b = (b * dark + (mod.horizon[2] - b * dark) * hb) * light;
            float a = tint * smooth(EL_MIN / 90f, 0f, eln[k]);
            rgba[k] = (Math.round(Skybeat.clamp(a, 0, 1) * 255) << 24) | (Math.round(Skybeat.clamp(r, 0, 1) * 255) << 16)
                    | (Math.round(Skybeat.clamp(g, 0, 1) * 255) << 8) | Math.round(Skybeat.clamp(b, 0, 1) * 255);
        }

    }

    private void draw(float partialTicks) {
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE), fog = GL11.glIsEnabled(GL11.GL_FOG);
        GlStateManager.pushMatrix();
        // vanilla has already turned the matrix for the sun; undo that so the pattern stays put
        GlStateManager.rotate(-mc.theWorld.getCelestialAngle(partialTicks) * 360f, 1, 0, 0);
        GlStateManager.rotate(90f, 0, 1, 0);
        GlStateManager.disableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int j = 0; j < EL; j++) {
            for (int i = 0; i < AZ; i++) {
                int k0 = j * (AZ + 1) + i, k1 = k0 + 1, k2 = k0 + AZ + 2, k3 = k0 + AZ + 1;
                v(wr, k0); v(wr, k1); v(wr, k2); v(wr, k3);
            }
        }
        tess.draw();
        GlStateManager.popMatrix();
        // back to the state vanilla expects for the sun
        GlStateManager.shadeModel(GL11.GL_FLAT);
        if (cull) GlStateManager.enableCull();
        if (fog) GlStateManager.enableFog();
        GlStateManager.enableTexture2D();
        GlStateManager.tryBlendFuncSeparate(770, 1, 1, 0);
        GlStateManager.color(1f, 1f, 1f, 1f - mc.theWorld.getRainStrength(partialTicks));
    }

    private void v(WorldRenderer wr, int k) {
        float[] p = pos[k];
        int c = rgba[k];
        wr.pos(p[0], p[1], p[2]).color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, (c >>> 24) & 0xFF).endVertex();
    }

    /** How strongly each of the three secondary colours shows at this point (0..1 each). */
    private void weights(String style, float az, float e, float[] p, float[] w) {
        float t = time;
        w[0] = w[1] = w[2] = 0;
        if ("Aurora".equals(style)) {
            for (int i = 0; i < 3; i++) {
                float wave = sin(az * 2 + i * 2.1f + t * 0.07f + 0.8f * sin(az * 5 + i + t * 0.11f));
                float center = 0.34f + 0.15f * i + 0.08f * wave;
                float width = 0.05f + 0.025f * sin(az * 3 + t * 0.2f + i);
                float d = (e - center) / width;
                float curtain = (float) Math.exp(-d * d) * (0.6f + 0.4f * sin(az * 23 + t * 0.6f + i * 4));
                float halo = 0.3f * (float) Math.exp(-d * d / 9f);
                w[i] = 0.95f * (curtain + halo);
            }
        } else if ("Nebula".equals(style)) {
            float x = p[0] / R, y = p[1] / R, z = p[2] / R;
            for (int i = 0; i < 3; i++) {
                float n = fbm(x * 1.9f + i * 7.3f + t * 0.012f, y * 1.9f + i * 3.1f, z * 1.9f - i * 5.7f + t * 0.008f);
                w[i] = 0.9f * smooth(0.5f, 0.78f, n);
            }
        } else if ("Gradient".equals(style)) {
            w[0] = 0.9f * smooth(0.8f, 0.05f, e);
            w[1] = 0.55f * smooth(0.3f, 1f, 0.5f + 0.5f * (float) Math.cos(az - t * 0.03f)) * (1f - e);
            w[2] = 0.45f * smooth(0.4f, 1f, 0.5f + 0.5f * (float) Math.cos(az + 2.6f + t * 0.02f)) * (1f - e * 0.6f);
        } else if ("Rays".equals(style)) {
            for (int i = 0; i < 3; i++) {
                float s = sin(az * 5 + i * 2.094f + t * 0.04f);
                w[i] = 0.8f * smooth(0.45f, 0.9f, s) * (0.35f + 0.65f * (1f - e));
            }
        } else if ("Waves".equals(style)) {
            for (int i = 0; i < 3; i++) {
                float s = sin(e * 16 + 1.3f * sin(az * 3 + t * 0.12f + i * 1.7f) + i * 2.094f - t * 0.25f);
                w[i] = 0.75f * smooth(0.5f, 0.92f, s);
            }
        } else if ("Swirl".equals(style)) {
            for (int i = 0; i < 3; i++) {
                float s = sin(az * 3 + e * 10 - t * 0.15f + i * 2.094f);
                w[i] = 0.78f * smooth(0.35f, 0.9f, s) * smooth(0f, 0.12f, e);
            }
        }
    }

    // ------------------------------------------------------------------ maths

    private static float sin(float x) { return (float) Math.sin(x); }

    /** Smoothstep from a to b (either direction). */
    private static float smooth(float a, float b, float x) {
        float t = Skybeat.clamp((x - a) / (b - a), 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static float fbm(float x, float y, float z) {
        return 0.65f * noise(x, y, z) + 0.35f * noise(x * 2.1f + 11.7f, y * 2.1f, z * 2.1f - 4.3f);
    }

    /** 3D value noise, 0..1. */
    private static float noise(float x, float y, float z) {
        int xi = (int) Math.floor(x), yi = (int) Math.floor(y), zi = (int) Math.floor(z);
        float xf = x - xi, yf = y - yi, zf = z - zi;
        float u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf), w = zf * zf * (3 - 2 * zf);
        float x00 = lerp(hash(xi, yi, zi), hash(xi + 1, yi, zi), u);
        float x10 = lerp(hash(xi, yi + 1, zi), hash(xi + 1, yi + 1, zi), u);
        float x01 = lerp(hash(xi, yi, zi + 1), hash(xi + 1, yi, zi + 1), u);
        float x11 = lerp(hash(xi, yi + 1, zi + 1), hash(xi + 1, yi + 1, zi + 1), u);
        return lerp(lerp(x00, x10, v), lerp(x01, x11, v), w);
    }

    private static float lerp(float a, float b, float t) { return a + (b - a) * t; }

    private static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }
}
