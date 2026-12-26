package com.sunclient.module.mods;

/**
 * Skybeat's sky dome, the 1.8.9 one: drawn over the vanilla sky (before the sun, moon and stars, so they stay
 * visible) and painted from four colours: the album's main colour fills the sky, the others form a pattern
 * across it (aurora, nebula, rays, waves, swirl or a plain gradient), fading into the fog at the horizon.
 * The pattern is painted per pixel into a 512x160 texture on a background thread; {@link com.sunclient.hooks.SkyGpu}
 * uploads and draws it inside the sky pass.
 */
final class SkybeatDome {
    static final int TW = 512, TH = 160;
    private static final int AZ = 64, EL = 24;
    static final float EL_MIN = -12f, R = 50f;

    private final Skybeat mod;
    /** Dome quads: x, y, z, u, v per vertex, 4 vertices per quad. */
    final float[] mesh = new float[AZ * EL * 4 * 5];
    final int quads = AZ * EL;
    private final float[] texAz = new float[TW * TH], texEl = new float[TW * TH], texDir = new float[TW * TH * 3];
    final int[] pixels = new int[TW * TH];
    volatile boolean fresh;
    private volatile long wantedAt;
    private Thread worker;
    private volatile float time;

    SkybeatDome(Skybeat mod) {
        this.mod = mod;
        float[] pos = new float[(AZ + 1) * (EL + 1) * 3], u = new float[(AZ + 1) * (EL + 1)], v = new float[(AZ + 1) * (EL + 1)];
        for (int j = 0; j <= EL; j++) {
            double e = Math.toRadians(EL_MIN + (90f - EL_MIN) * j / EL);
            for (int i = 0; i <= AZ; i++) {
                double a = Math.PI * 2 * i / AZ;
                int k = j * (AZ + 1) + i;
                pos[k * 3] = (float) (Math.sin(a) * Math.cos(e) * R);
                pos[k * 3 + 1] = (float) (Math.sin(e) * R);
                pos[k * 3 + 2] = (float) (-Math.cos(a) * Math.cos(e) * R);
                u[k] = (float) i / AZ;
                v[k] = (float) j / EL;
            }
        }
        int o = 0;
        for (int j = 0; j < EL; j++) for (int i = 0; i < AZ; i++) {
            int k0 = j * (AZ + 1) + i;
            for (int k : new int[]{k0, k0 + 1, k0 + AZ + 2, k0 + AZ + 1}) {
                mesh[o++] = pos[k * 3]; mesh[o++] = pos[k * 3 + 1]; mesh[o++] = pos[k * 3 + 2]; mesh[o++] = u[k]; mesh[o++] = v[k];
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

    void frame(float dt) { if (mod.motion.on()) time += dt; }

    /** Called while the sky is drawn: keeps the painter running and paints the first frame right away. */
    void wanted() {
        wantedAt = System.nanoTime();
        if (worker == null || !worker.isAlive()) {
            synchronized (pixels) { compute(); }
            fresh = true;
            worker = new Thread(() -> {
                while (true) {
                    try {
                        Thread.sleep(50);
                        if (System.nanoTime() - wantedAt > 500_000_000L || fresh) continue;
                        synchronized (pixels) { compute(); }
                        fresh = true;
                    } catch (InterruptedException e) {
                        return;
                    } catch (Throwable t) {
                        // a half-updated colour set must never kill the thread
                    }
                }
            }, "Sun Skybeat sky");
            worker.setDaemon(true);
            worker.setPriority(Thread.MIN_PRIORITY);
            worker.start();
        }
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
            float dark = 1f - 0.16f * e * e;
            float hb = 0.85f * smooth(0.24f, 0f, el);
            r = (r * dark + (hz[0] - r * dark) * hb) * light;
            g = (g * dark + (hz[1] - g * dark) * hb) * light;
            b = (b * dark + (hz[2] - b * dark) * hb) * light;
            float a = tint * smooth(EL_MIN / 90f, 0f, el);
            pixels[k] = (Math.round(Skybeat.clamp(a, 0, 1) * 255) << 24) | (Math.round(Skybeat.clamp(r, 0, 1) * 255) << 16)
                    | (Math.round(Skybeat.clamp(g, 0, 1) * 255) << 8) | Math.round(Skybeat.clamp(b, 0, 1) * 255);
        }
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
        } else if ("Rays".equals(style)) {
            for (int i = 0; i < 3; i++) {
                // shafts of light hanging in the air: each ends at its own height well above the ground, drifting up and
                // down a little, and they fade out before they could all meet in one point overhead
                float s = sin(az * 5 + i * 2.094f + t * 0.04f + 0.7f * sin(az * 2 + i * 1.3f) + 0.35f * sin(e * 5 + i * 2 + t * 0.1f));
                float foot = 0.33f + 0.09f * sin(az * 3 + i * 1.9f + t * 0.16f) + 0.05f * sin(az * 7 - t * 0.11f + i);
                w[i] = 0.7f * smooth(0.25f, 1f, s) * smooth(foot, foot + 0.3f, e) * smooth(0.97f, 0.66f, e);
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
