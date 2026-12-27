package com.sunclient.sky;

/**
 * The beat of the music that is playing, for Skybeat. Listens to the player's sound on this computer, keeps a few
 * milliseconds of it to measure how strong the bass is, and forgets it: nothing is recorded, saved or sent. Works on
 * its own thread and only while something that moves to the beat is on screen.
 */
public final class Beats {
    private Beats() {}

    /** Where the sound comes from (each system has its own way). Mono samples, -1..1. */
    public interface Source {
        /** Starts listening to this player ("Spotify", "Music"); null = it works, else why it can't. "" = try again later. */
        String open(String app);
        int rate();
        /** Copies what came in since the last call; returns how many samples. */
        int read(float[] into);
        void close();
    }

    /** Shown in the options. */
    public static volatile String status = "";

    private static volatile long wantedAt, beatAt;
    private static volatile float bass, beat;
    private static volatile int count;
    private static volatile String app = "";
    private static volatile boolean playing, hearing;
    private static Thread worker;

    /** Every frame while something moves to the beat. */
    public static void want(final Source source, String player, boolean isPlaying) {
        wantedAt = System.nanoTime();
        app = player;
        playing = isPlaying;
        if (worker != null && worker.isAlive()) return;
        worker = new Thread(new Runnable() { public void run() { listen(source); } }, "Sun beats");
        worker.setDaemon(true);
        worker.start();
    }

    /** How strong the bass is right now, 0..1. */
    public static float bass() { return playing && fresh() ? bass : 0; }

    /** Jumps to 1 on a beat and falls back within a moment. */
    public static float pop() {
        if (!playing || !fresh()) return 0;
        float t = (System.nanoTime() - beatAt) / 1e9f;
        return t < 0 || t > 1.2f ? 0 : beat * (float) Math.exp(-t / 0.15f);
    }

    /** Hearing the music right now. */
    public static boolean live() { return playing && fresh() && hearing; }

    /** Beats heard so far. */
    public static int count() { return count; }

    private static boolean fresh() { return System.nanoTime() - wantedAt < 1_000_000_000L; }

    private static void listen(Source source) {
        String on = null;
        float[] in = new float[8192];
        long tryAt = 0, heardAt = System.nanoTime();
        Meter m = null;
        try {
            while (System.nanoTime() - wantedAt < 3_000_000_000L) {
                long now = System.nanoTime();
                if (on != null && !on.equals(app)) { source.close(); on = null; tryAt = 0; }
                if (on == null) {
                    if (!playing || now < tryAt) { Thread.sleep(60); continue; }
                    String want = app, why = source.open(want);
                    if (why != null) {
                        if (!why.isEmpty()) status = why;
                        tryAt = now + (why.isEmpty() ? 2_000_000_000L : 10_000_000_000L);
                        continue;
                    }
                    on = want;
                    m = new Meter(source.rate());
                    heardAt = now;
                }
                int n = source.read(in);
                boolean sound = false;
                for (int i = 0; i < n && !sound; i++) sound = in[i] > 1e-5f || in[i] < -1e-5f;
                if (sound || !playing) { heardAt = now; if (sound) { status = "Moving to the music"; hearing = true; } }
                else if (now - heardAt > 5_000_000_000L) {
                    status = System.getProperty("os.name", "").startsWith("Mac")
                            ? "No sound yet: allow Sun Client in System Settings, Privacy & Security, Screen & System Audio Recording"
                            : "No sound from the player yet";
                    hearing = false;
                    source.close();                    // allowed or started in the meantime: a new try notices
                    on = null;
                    tryAt = now + 10_000_000_000L;
                    continue;
                }
                if (m.add(in, n)) { beat = m.strength; beatAt = now; count++; }
                bass = m.bass;
                Thread.sleep(6);
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            status = "Can't listen to the music here";
        } finally {
            bass = 0;
            hearing = false;
            if (on != null) source.close();
        }
    }

    /** Measures the bass and finds the beats in it. */
    public static final class Meter {
        private static final int HOP = 256;
        private final float low, dt;
        private float a, b, sum, peak = 0.02f, mean, last, before;
        private int count;
        private float quiet = 1;
        public float bass, strength;

        public Meter(int rate) {
            low = 1 - (float) Math.exp(-2 * Math.PI * 130 / rate);
            dt = (float) HOP / rate;
        }

        /** True when a beat fell into these samples. */
        public boolean add(float[] s, int n) {
            boolean hit = false;
            for (int i = 0; i < n; i++) {
                a += (s[i] - a) * low;
                b += (a - b) * low;                    // two gentle filters in a row: kick drum and bass stay
                sum += b * b;
                if (++count < HOP) continue;
                float e = (float) Math.sqrt(sum / HOP);
                sum = 0; count = 0;
                peak = Math.max(Math.max(e, 0.004f), peak * (float) Math.exp(-dt / 7));      // follows how loud the song is
                float v = e / peak, rise = v - before;
                before = last; last = v;
                quiet += dt;
                if (v > 0.32f && v > mean * 1.3f && rise > 0.10f && quiet > 0.19f) {
                    hit = true;
                    quiet = 0;
                    strength = Math.min(1, 0.45f + v * 0.35f + rise * 0.6f);
                }
                mean += (v - mean) * (1 - (float) Math.exp(-dt / 0.45f));
                float k = v > bass ? 0.012f : 0.14f;
                bass += (v - bass) * (1 - (float) Math.exp(-dt / k));
            }
            return hit;
        }
    }
}
