package com.sunclient.sky;

/**
 * The light around Skybeat's sun: a glow at its edge and beams that run out from it across the sky. Painted on a worker
 * thread as a round map (across = direction around the sun, down = distance from it) and drawn on a cap of the sky that
 * is turned with the sun, so the beams stay on it while you drag it. Used by every game version.
 */
public final class SunRays {
    /** Texture size: directions around the sun x distances from it. */
    public static final int TW = 768, TH = 96;
    private static final int AROUND = 64, OUT = 20;
    /** How far the light reaches (degrees from the sun). */
    private static final float REACH = 105, BEND = 1.7f, R = 50;

    /** Quads: x, y, z, u, v per vertex, 4 vertices each; the sun is at -z, its top at +y. */
    public final float[] mesh = new float[AROUND * OUT * 4 * 5];
    public final int quads = AROUND * OUT;
    /** Straight-alpha ARGB. Lock it while reading. */
    public final int[] pixels = new int[TW * TH];
    public volatile boolean fresh;

    // what the painter needs, set every frame
    private volatile float[][] colours = {{1, 1, 1}, {1, 1, 1}, {1, 1, 1}, {1, 1, 1}};
    private volatile float light = 1, radius = 6, height = 90, spin, time;
    private volatile long wantedAt;
    private volatile boolean beating;
    private volatile float bass, pop;
    private volatile int beats;
    // how much light the haze at the horizon leaves, kept until the sun moves
    private final float[] air = new float[TW * TH];
    private float airHeight = Float.NaN, airSpin;
    private Thread worker;

    public SunRays() {
        int o = 0;
        for (int j = 0; j < OUT; j++) for (int i = 0; i < AROUND; i++)
            for (int[] c : new int[][]{{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j + 1}}) {
                double phi = Math.PI * 2 * c[0] / AROUND, th = Math.toRadians(degrees((float) c[1] / OUT));
                mesh[o++] = (float) (Math.sin(th) * Math.sin(phi) * R);
                mesh[o++] = (float) (Math.sin(th) * Math.cos(phi) * R);
                mesh[o++] = (float) (-Math.cos(th) * R);
                mesh[o++] = (float) c[0] / AROUND;
                mesh[o++] = (float) c[1] / OUT;
            }
    }

    /** Distance from the sun at this row of the picture: finer near the sun. */
    private static float degrees(float v) { return REACH * (float) Math.pow(v, BEND); }

    public void frame(float dt) { time += dt; }

    /** The music's beat this frame ({@link Beats}); on = the beams move to it. */
    public void beat(boolean on, float bass, float pop, int beats) { beating = on; this.bass = on ? bass : 0; this.pop = on ? pop : 0; this.beats = beats; }

    /**
     * Called while the sun is drawn.
     *
     * @param c       the four sky colours
     * @param light   how bright the day is, 0..1
     * @param radius  the sun's size, degrees
     * @param height  the sun's elevation, degrees
     * @param spin    how far the cap is turned about the sun, degrees
     */
    public void show(float[][] c, float light, float radius, float height, float spin) {
        float[][] copy = new float[4][];
        for (int i = 0; i < 4; i++) copy[i] = c[i].clone();
        colours = copy;
        this.light = light; this.radius = radius; this.height = height; this.spin = spin;
        wantedAt = System.nanoTime();
        if (worker != null && worker.isAlive()) return;
        synchronized (pixels) { paint(); }
        fresh = true;
        worker = new Thread(new Runnable() {
            public void run() {
                while (true) {
                    try {
                        Thread.sleep(beating ? 30 : 70);
                        if (System.nanoTime() - wantedAt > 500_000_000L || fresh) continue;
                        synchronized (pixels) { paint(); }
                        fresh = true;
                    } catch (InterruptedException e) { return; }
                    catch (Throwable ignored) {}        // a half-updated colour set must never end the painter
                }
            }
        }, "Sun rays");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    private void paint() {
        float[][] c = colours;
        float t = time, r0 = radius, bright = 0.5f + 0.5f * light;
        boolean on = beating;
        float low = bass, hit = pop, turn = beats % 4096;
        float[] ray = new float[TW], len = new float[TW];
        float[][] col = new float[TW][3];
        for (int x = 0; x < TW; x++) {
            float u = (x + 0.5f) / TW;
            // broad shafts, split into finer beams; each layer turns its own way, slowly
            float broad = noise(u, 9, t * 0.05f, 1), mid = noise(u, 23, t * 0.08f, 2), fine = noise(u, 71, t * 0.11f, 3);
            float v = 0.34f * broad + 0.40f * mid + 0.26f * fine;
            ray[x] = smooth(0.36f, 0.74f, v);
            len[x] = 16 + 44 * noise(u, 13, t * 0.07f, 4) * (0.6f + 0.4f * broad);
            float pick = noise(u, 7, t * 0.03f, 5) * 3 - 0.001f;
            int i = Math.max(0, Math.min(2, (int) pick));
            float[] a = c[1 + i], b = c[1 + Math.min(2, i + 1)];
            float k = smooth(0.3f, 0.7f, pick - i);
            for (int n = 0; n < 3; n++) col[x][n] = a[n] + (b[n] - a[n]) * k;
            if (on) {
                // the bass pushes all beams, every beat throws out a few others
                float leap = hit * smooth(0.35f, 0.8f, noise(u, 19, turn, 6));
                len[x] *= 0.75f + 0.45f * low + 1.1f * leap;
                ray[x] = Math.min(1.15f, ray[x] * (0.62f + 0.38f * low) + 0.55f * leap);
            }
        }
        haze(height, spin);
        for (int y = 0; y < TH; y++) {
            float th = degrees((y + 0.5f) / TH), d = Math.max(0, th - r0 * 0.9f);
            float edge = (float) Math.exp(-d / (r0 * 0.28f)), halo = (float) Math.exp(-d / (r0 * (1.5f + 0.5f * low + 0.6f * hit))), end = smooth(REACH, REACH * 0.55f, th);
            for (int x = 0; x < TW; x++) {
                float beam = Math.min(0.95f, 0.85f * ray[x]) * (float) Math.exp(-d / len[x]) * end;
                float g = Math.min(1, 0.95f * edge + (0.5f + 0.12f * low + 0.18f * hit) * halo);
                float a = (1 - (1 - beam) * (1 - g)) * air[y * TW + x] * bright;
                float white = Math.min(1, 0.30f + 0.62f * edge + 0.35f * halo);
                int p = Math.round(Math.max(0, Math.min(1, a)) * 255) << 24;
                for (int n = 0; n < 3; n++) {
                    float w = n == 0 ? 1f : n == 1 ? 0.95f : 0.84f;                  // sunlight: a warm white
                    p |= Math.round(Math.max(0, Math.min(1, col[x][n] + (w - col[x][n]) * white)) * 255) << (16 - 8 * n);
                }
                pixels[y * TW + x] = p;
            }
        }
    }

    /** The light dies in the haze at the horizon. */
    private void haze(float height, float spin) {
        if (Math.abs(height - airHeight) < 0.05f && Math.abs(spin - airSpin) < 0.05f) return;
        airHeight = height; airSpin = spin;
        double se = Math.sin(Math.toRadians(height)), ce = Math.cos(Math.toRadians(height));
        double[] cos = new double[TW];
        for (int x = 0; x < TW; x++) cos[x] = Math.cos(Math.PI * 2 * (x + 0.5f) / TW - Math.toRadians(spin));
        for (int y = 0; y < TH; y++) {
            double th = Math.toRadians(degrees((y + 0.5f) / TH)), ct = Math.cos(th), st = Math.sin(th);
            for (int x = 0; x < TW; x++)
                air[y * TW + x] = smooth(-1, 16, (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, se * ct + ce * st * cos[x])))));
        }
    }

    // ------------------------------------------------------------------ maths

    private static float smooth(float a, float b, float x) {
        float t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /** Smooth noise around the circle ({@code n} steps, no seam) that changes with {@code t}. */
    private static float noise(float u, int n, float t, int seed) {
        float x = u * n;
        int xi = (int) Math.floor(x), ti = (int) Math.floor(t);
        float fx = x - xi, ft = t - ti;
        fx = fx * fx * (3 - 2 * fx); ft = ft * ft * (3 - 2 * ft);
        int a = xi % n, b = (xi + 1) % n;
        float lo = hash(a, ti, seed) * (1 - fx) + hash(b, ti, seed) * fx, hi = hash(a, ti + 1, seed) * (1 - fx) + hash(b, ti + 1, seed) * fx;
        return lo + (hi - lo) * ft;
    }

    private static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0xFFFFFF) / (float) 0xFFFFFF;
    }
}
