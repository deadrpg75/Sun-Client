package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/**
 * The launcher's animation clock: one Swing timer at ~60 fps that runs only while something moves, plus easing
 * curves and {@link Value}, a number that glides to its target and repaints its component on every frame.
 */
final class Anim {
    /** One running animation; return false when it is finished. */
    interface Frame { boolean tick(long nowMs); }

    private static final List<Frame> active = new ArrayList<Frame>();
    private static Thread clock;
    private static volatile boolean pending;
    /** Frame interval in nanoseconds: the display's refresh rate (60 or 120 Hz on ProMotion), at least 60 fps. */
    static final long PERIOD = 1_000_000_000L / refreshRate();
    // frame pacing stats for -Dsun.perf
    static long frames, late, worstNs, lastFrameNs;
    /** Home's own painting for -Dsun.perf: how many paints, their total and worst time, gaps over 1.5 frames. */
    static long homePaints, homePaintNs, homeWorstNs, homeLastNs, homeGaps;

    static final boolean PERF_LOG = Boolean.getBoolean("sun.perf.log");

    /** Perf log: prints every UI-thread event that takes longer than 20 ms. */
    static void watchEvents() {
        if (!PERF_LOG) return;
        java.awt.Toolkit.getDefaultToolkit().getSystemEventQueue().push(new java.awt.EventQueue() {
            @Override protected void dispatchEvent(java.awt.AWTEvent e) {
                long t0 = System.nanoTime();
                super.dispatchEvent(e);
                long d = System.nanoTime() - t0;
                if (d > 20_000_000L) {
                    String what = e.getClass().getSimpleName();
                    if (e instanceof java.awt.event.InvocationEvent) what += " " + String.valueOf(e).replaceAll(".*runnable=([^,]+).*", "$1");
                    else if (e.getSource() != null) what += " " + e.getSource().getClass().getSimpleName();
                    System.out.println(String.format("  slow event %.1f ms: %s (%s)", d / 1e6, what, perfPhase));
                }
            }
        });
    }
    static volatile long perfT0;
    static volatile String perfPhase = "";
    static long otherPaints, otherNs, otherWorstNs;
    static void otherPainted(long t0) { long d = System.nanoTime() - t0; otherPaints++; otherNs += d; if (d > otherWorstNs) otherWorstNs = d; }

    static final long[] secNs = new long[5];
    private static long secAt;
    static void secStart(long t) { secAt = t; }
    static void sec(int i) { long n = System.nanoTime(); secNs[i] += n - secAt; secAt = n; }

    static void homePainted(long startNs) {
        long end = System.nanoTime(), d = end - startNs;
        homePaints++;
        homePaintNs += d;
        if (d > homeWorstNs) homeWorstNs = d;
        if (homeLastNs != 0 && startNs - homeLastNs > PERIOD * 3 / 2) homeGaps++;
        homeLastNs = startNs;
    }

    private Anim() {}

    /** Windows sleeps in 15.6 ms steps unless something asks for 1 ms timer resolution; see {@link #hiResTimer}. */
    static final boolean WINDOWS = System.getProperty("os.name", "").startsWith("Windows");

    /**
     * Windows only: a thread that sleeps forever. HotSpot raises the system timer to 1 ms (timeBeginPeriod) for any
     * sleep that isn't a multiple of 10 ms, for as long as it lasts, so this keeps every sleep and park in the process
     * precise. Without it a 16.7 ms frame wait often became 31 ms (frames at 30-45 fps).
     */
    static void hiResTimer() {
        if (!WINDOWS || hiRes != null) return;
        hiRes = new Thread(() -> {
            while (true) try { Thread.sleep(Integer.MAX_VALUE); } catch (InterruptedException e) { return; }
        }, "sun-hires-timer");
        hiRes.setDaemon(true);
        hiRes.start();
    }
    private static Thread hiRes;

    /** Waits until {@code deadline} (nanoTime): parks for most of it, then (Windows) yields through the last 1.5 ms. */
    private static void waitUntil(long deadline) {
        long wait = deadline - System.nanoTime();
        if (!WINDOWS) { if (wait > 0) java.util.concurrent.locks.LockSupport.parkNanos(wait); return; }
        if (wait > 2_000_000L) java.util.concurrent.locks.LockSupport.parkNanos(wait - 1_500_000L);
        while (System.nanoTime() < deadline) Thread.yield();
    }

    private static int refreshRate() {
        try {
            int r = GraphicsEnvironment.isHeadless() ? 60
                    : GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getDisplayMode().getRefreshRate();
            return r >= 60 && r <= 144 ? r : 60;
        } catch (Throwable t) { return 60; }
    }

    /**
     * Runs {@code f} once per display frame until it returns false. Frames come from a dedicated thread paced on
     * System.nanoTime (a Swing Timer only has whole-millisecond steps and drifts against the display, which shows
     * as a hitch every few frames); each frame runs on the Swing thread, and a frame is never queued twice.
     */
    static void run(Frame f) {
        if (!active.contains(f)) active.add(f);
        if (clock != null) { synchronized (Anim.class) { idle = false; Anim.class.notifyAll(); } return; }
        hiResTimer();
        clock = new Thread(() -> {
            long next = System.nanoTime();
            while (true) {
                synchronized (Anim.class) {
                    while (idle) { try { Anim.class.wait(); } catch (InterruptedException e) { return; } next = System.nanoTime(); }
                }
                next += PERIOD;
                long wait = next - System.nanoTime();
                if (wait > 0) waitUntil(next);
                else if (wait < -PERIOD * 2) next = System.nanoTime();          // fell behind: don't try to catch up
                if (pending) continue;
                pending = true;
                SwingUtilities.invokeLater(Anim::tick);
            }
        }, "sun-anim");
        clock.setDaemon(true);
        clock.setPriority(Thread.MAX_PRIORITY);
        clock.start();
    }

    private static volatile boolean idle;

    private static void tick() {
        pending = false;
        long ns = System.nanoTime();
        if (lastFrameNs != 0) {
            long d = ns - lastFrameNs;
            frames++;
            if (d > PERIOD * 3 / 2) { late++; if (PERF_LOG) System.out.println(String.format("  late %.1f ms at +%d ms (%s)", d / 1e6, (ns - perfT0) / 1_000_000, perfPhase)); }
            if (d > worstNs) worstNs = d;
        }
        lastFrameNs = ns;
        long now = System.currentTimeMillis();
        for (Frame fr : new ArrayList<Frame>(active)) {
            boolean more;
            try { more = fr.tick(now); } catch (RuntimeException ex) { more = false; }
            if (!more) active.remove(fr);
        }
        synchronized (Anim.class) {
            idle = active.isEmpty();
            if (idle) lastFrameNs = 0;
            else Anim.class.notifyAll();
        }
    }

    static void stop(Frame f) { active.remove(f); }

    static float clamp(float t) { return t < 0 ? 0 : t > 1 ? 1 : t; }
    static float outCubic(float t) { t = clamp(t); float u = 1 - t; return 1 - u * u * u; }
    static float inOutCubic(float t) { t = clamp(t); return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2; }
    static float outBack(float t) { t = clamp(t); float c1 = 1.55f, c3 = c1 + 1; float u = t - 1; return 1 + c3 * u * u * u + c1 * u * u; }
    static float outQuint(float t) { t = clamp(t); float u = 1 - t; return 1 - u * u * u * u * u; }

    /** A number that animates to its target over {@code ms} with an ease-out curve, repainting {@code c}. */
    static final class Value implements Frame {
        private float from, to;
        private long start;
        private int ms = 1;
        private final Component c;
        private boolean back;

        Value(float v, Component c) { from = to = v; this.c = c; }

        float get() {
            float t = clamp((System.currentTimeMillis() - start) / (float) ms);
            float e = back ? outBack(t) : outCubic(t);
            return from + (to - from) * e;
        }

        float target() { return to; }

        boolean isMoving() { return System.currentTimeMillis() - start < ms; }

        void to(float target, int durationMs) { to(target, durationMs, false); }

        void to(float target, int durationMs, boolean overshoot) {
            if (target == to) return;
            from = get();
            to = target;
            ms = Math.max(1, durationMs);
            back = overshoot;
            start = System.currentTimeMillis();
            run(this);
        }

        void set(float v) { from = to = v; start = 0; }

        public boolean tick(long now) {
            if (c != null) c.repaint();
            return now - start < ms;
        }
    }
}
