package com.sunclient.module.mods;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

/**
 * Skybeat's sky: a dome drawn over the vanilla sky (before the sun, moon and stars, so they stay
 * visible) and painted from four colours: the album's main colour fills the sky, the others form a
 * pattern across it (aurora curtains, nebula clouds, rays, waves, a swirl, or a plain gradient), and
 * everything fades into the tinted fog at the horizon. Brightness follows vanilla's day / night / rain.
 *
 * The pattern is painted per pixel into a 512x160 texture on a background thread and drawn with linear
 * filtering. (It used to be vertex colours on a 96x40 grid, which relied on smooth shading; OptiFine left
 * GL in flat shading behind GlStateManager's back, so the sky showed as big coloured squares.)
 */
final class SkybeatSky {
    /** Texture resolution: azimuth x elevation (EL_MIN..90 degrees). Filtered linearly, so it is smooth at any screen size. */
    private static final int TW = 512, TH = 160;
    /** Dome mesh (only carries the texture, so it can stay coarse). */
    private static final int AZ = 64, EL = 24;
    private static final float EL_MIN = -12f, R = 50f;

    private final Skybeat mod;
    private final Minecraft mc = Minecraft.getMinecraft();
    private final float[] meshPos = new float[(AZ + 1) * (EL + 1) * 3];
    private final float[] meshU = new float[(AZ + 1) * (EL + 1)], meshV = new float[(AZ + 1) * (EL + 1)];
    // per texel: azimuth (radians), elevation 0..1 (negative below the horizon) and the unit direction
    private final float[] texAz = new float[TW * TH], texEl = new float[TW * TH], texDir = new float[TW * TH * 3];
    private final int[] pixels = new int[TW * TH];
    private final java.nio.IntBuffer upload = org.lwjgl.BufferUtils.createIntBuffer(TW * TH);
    private volatile boolean fresh;          // pixels hold a new frame waiting for upload
    private volatile long wantedAt;          // the render thread asked for a new frame
    private int tex = -1;
    private Thread worker;
    private volatile float time;

    SkybeatSky(Skybeat mod) {
        this.mod = mod;
        for (int j = 0; j <= EL; j++) {
            float el = EL_MIN + (90f - EL_MIN) * j / EL;
            double e = Math.toRadians(el);
            for (int i = 0; i <= AZ; i++) {
                double a = Math.PI * 2 * i / AZ;
                int k = j * (AZ + 1) + i;
                meshPos[k * 3] = (float) (Math.sin(a) * Math.cos(e) * R);
                meshPos[k * 3 + 1] = (float) (Math.sin(e) * R);
                meshPos[k * 3 + 2] = (float) (-Math.cos(a) * Math.cos(e) * R);
                meshU[k] = (float) i / AZ;
                meshV[k] = (float) j / EL;
            }
        }
        for (int y = 0; y < TH; y++) {
            float el = EL_MIN + (90f - EL_MIN) * (y + 0.5f) / TH;
            double e = Math.toRadians(el);
            for (int x = 0; x < TW; x++) {
                double a = Math.PI * 2 * (x + 0.5) / TW;
                int k = y * TW + x;
                texAz[k] = (float) a;
                texEl[k] = el / 90f;
                texDir[k * 3] = (float) (Math.sin(a) * Math.cos(e));
                texDir[k * 3 + 1] = (float) Math.sin(e);
                texDir[k * 3 + 2] = (float) (-Math.cos(a) * Math.cos(e));
            }
        }
    }

    private final com.sunclient.sky.SunRays rays = new com.sunclient.sky.SunRays();
    private int raysTex = -1;
    private java.nio.IntBuffer raysUpload;

    /** The light of the Rays sky, on a cap of the sky turned with the sun. */
    private void drawRays(float partialTicks) {
        float alpha = mod.stage.alpha() * Math.min(1f, mod.amount), az = mod.stage.azimuth();
        if (!mod.sunSky() || alpha < 0.004f) return;
        mod.beams(rays);
        rays.show(mod.colors, mod.lastLight, mod.stage.sunRadius(), mod.stage.elevation(), -az);
        int tw = com.sunclient.sky.SunRays.TW, th = com.sunclient.sky.SunRays.TH;
        if (raysTex < 0) {
            raysTex = texture(tw, th);
            raysUpload = org.lwjgl.BufferUtils.createIntBuffer(tw * th);
        }
        if (rays.fresh) {
            synchronized (rays.pixels) {
                raysUpload.clear();
                raysUpload.put(rays.pixels).flip();
                rays.fresh = false;
            }
            GlStateManager.bindTexture(raysTex);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, tw, th, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, raysUpload);
        }
        begin(partialTicks, raysTex, alpha);
        GlStateManager.rotate(-az, 0, 1, 0);
        GlStateManager.rotate(mod.stage.elevation(), 1, 0, 0);
        GlStateManager.rotate(-az, 0, 0, 1);
        WorldRenderer wr = Tessellator.getInstance().getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        float[] m = rays.mesh;
        for (int i = 0; i < m.length; i += 5) wr.pos(m[i], m[i + 1], m[i + 2]).tex(m[i + 3], m[i + 4]).endVertex();
        end(partialTicks);
    }

    private static int texture(int w, int h) {
        int id = GL11.glGenTextures();
        GlStateManager.bindTexture(id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, (java.nio.IntBuffer) null);
        return id;
    }

    void frame(float dt) {
        if (mod.motion.on()) { time += dt; rays.frame(dt); }
    }

    void render(float partialTicks) {
        float tint = mod.tint();
        if (tint <= 0.003f || mc.theWorld == null || !mc.theWorld.provider.isSurfaceWorld()) return;
        ensureWorker();
        wantedAt = System.nanoTime();
        if (tex < 0) {
            tex = texture(TW, TH);
            synchronized (pixels) { compute(); }   // first frame right away, so the sky never pops in
            fresh = true;
        }
        if (fresh) {
            synchronized (pixels) {
                upload.clear();
                upload.put(pixels).flip();
                fresh = false;
            }
            GlStateManager.bindTexture(tex);
            GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, TW, TH, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, upload);
        }
        draw(partialTicks);
        drawRays(partialTicks);
    }

    /** Paints the sky texture on its own thread, ~30 times a second while the sky is being drawn. */
    private void ensureWorker() {
        if (worker != null && worker.isAlive()) return;
        worker = new Thread(new Runnable() {
            public void run() {
                while (true) {
                    try {
                        Thread.sleep(50);
                        if (System.nanoTime() - wantedAt > 500_000_000L || fresh) continue;   // sky not shown, or not uploaded yet
                        synchronized (pixels) { compute(); }
                        fresh = true;
                    } catch (InterruptedException e) {
                        return;
                    } catch (Throwable t) {
                        // a half-updated colour set must never kill the thread
                    }
                }
            }
        }, "Sun Skybeat sky");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    private void compute() {
        float tint = mod.tint();
        float light = Math.max(mod.lastLight, 0.09f);
        float[][] c = new float[4][];
        for (int i = 0; i < 4; i++) c[i] = mod.colors[i].clone();
        float[] hz = mod.horizon.clone();
        String style = mod.style.get();
        float t = time;
        float[] w = new float[3], p = new float[3];
        for (int k = 0; k < pixels.length; k++) {
            float el = texEl[k], e = Math.max(0f, el);
            p[0] = texDir[k * 3] * R; p[1] = texDir[k * 3 + 1] * R; p[2] = texDir[k * 3 + 2] * R;
            weights(style, texAz[k], e, p, w, t);
            float r = c[0][0], g = c[0][1], b = c[0][2];
            for (int i = 0; i < 3; i++) {
                float f = Math.min(1f, w[i]);
                r += (c[i + 1][0] - r) * f;
                g += (c[i + 1][1] - g) * f;
                b += (c[i + 1][2] - b) * f;
            }
            float dark = 1f - 0.16f * e * e;                   // a little deeper toward the zenith
            float hb = 0.85f * smooth(0.24f, 0f, el);          // melt into the fog at the horizon
            r = (r * dark + (hz[0] - r * dark) * hb) * light;
            g = (g * dark + (hz[1] - g * dark) * hb) * light;
            b = (b * dark + (hz[2] - b * dark) * hb) * light;
            float a = tint * smooth(EL_MIN / 90f, 0f, el);
            pixels[k] = (Math.round(Skybeat.clamp(a, 0, 1) * 255) << 24) | (Math.round(Skybeat.clamp(r, 0, 1) * 255) << 16)
                    | (Math.round(Skybeat.clamp(g, 0, 1) * 255) << 8) | Math.round(Skybeat.clamp(b, 0, 1) * 255);
        }
    }

    private boolean cull, fog;

    /** Ready to draw a piece of the sky in world directions; {@link #end} puts back what vanilla expects. */
    private void begin(float partialTicks, int texture, float alpha) {
        cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        fog = GL11.glIsEnabled(GL11.GL_FOG);
        GlStateManager.pushMatrix();
        // vanilla has already turned the matrix for the sun; undo that so the pattern stays put
        GlStateManager.rotate(-mc.theWorld.getCelestialAngle(partialTicks) * 360f, 1, 0, 0);
        GlStateManager.rotate(90f, 0, 1, 0);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(texture);
        GlStateManager.disableAlpha();
        GlStateManager.disableFog();
        GlStateManager.disableCull();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        // OptiFine and others set GL colour directly, so GlStateManager's cache can't be trusted here
        GlStateManager.resetColor();
        GlStateManager.color(1f, 1f, 1f, alpha);
    }

    private void draw(float partialTicks) {
        begin(partialTicks, tex, 1f);
        WorldRenderer wr = Tessellator.getInstance().getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        for (int j = 0; j < EL; j++) {
            for (int i = 0; i < AZ; i++) {
                int k0 = j * (AZ + 1) + i, k1 = k0 + 1, k2 = k0 + AZ + 2, k3 = k0 + AZ + 1;
                v(wr, k0); v(wr, k1); v(wr, k2); v(wr, k3);
            }
        }
        end(partialTicks);
    }

    private void end(float partialTicks) {
        Tessellator.getInstance().draw();
        GlStateManager.popMatrix();
        // back to the state vanilla expects for the sun
        if (cull) GlStateManager.enableCull();
        if (fog) GlStateManager.enableFog();
        GlStateManager.enableTexture2D();
        GlStateManager.tryBlendFuncSeparate(770, 1, 1, 0);
        GlStateManager.color(1f, 1f, 1f, 1f - mc.theWorld.getRainStrength(partialTicks));
    }

    private void v(WorldRenderer wr, int k) {
        wr.pos(meshPos[k * 3], meshPos[k * 3 + 1], meshPos[k * 3 + 2]).tex(meshU[k], meshV[k]).endVertex();
    }

    /** How strongly each of the three secondary colours shows at this point (0..1 each). */
    private void weights(String style, float az, float e, float[] p, float[] w, float t) {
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
        } else if ("Rays".equals(style)) {        // a calm sky: the light comes from the sun (SunRays)
            w[0] = 0.30f * smooth(0.75f, 0.05f, e);
            w[1] = 0.16f * smooth(0.45f, 1f, 0.5f + 0.5f * (float) Math.cos(az - t * 0.02f)) * (1f - e);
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
