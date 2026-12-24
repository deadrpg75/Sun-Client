package com.sunclient.util;

import com.sunclient.SunClient;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.Map;

/**
 * Freeze recorder: when no frame has started for {@link #LIMIT_MS}, writes what the game was doing into
 * logs/latest.log ("[freeze]" lines), and how long it took once it moves again. A background thread watches; the game
 * only stores the time each frame. The same file is used by every version (Java 8).
 */
public final class FreezeLog {
    private static final long LIMIT_MS = 330;
    private static final long[] SAMPLES_MS = {LIMIT_MS, 1000, 3000, 10000};
    private static final int MOST = 25, DEPTH = 45;

    private static volatile long lastNs;
    private static volatile Thread game;
    private static volatile Object screen;
    private static volatile boolean world;
    private static long testAt = Boolean.getBoolean("sun.freezetest") ? System.nanoTime() + 20000000000L : 0;

    private FreezeLog() {}

    /** At the start of every frame, on the game's own thread. */
    public static void frame(Object openScreen, boolean inWorld) {
        if (game == null) { game = Thread.currentThread(); watch(); }
        screen = openScreen;
        world = inWorld;
        lastNs = System.nanoTime();
        if (testAt != 0 && lastNs > testAt) {                    // test hook: one 1.5 s freeze
            testAt = 0;
            try { Thread.sleep(1500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }

    private static String where() {
        Object s = screen;
        return (world ? "in a world" : "not in a world") + ", screen " + (s == null ? "none" : s.getClass().getName());
    }

    private static void watch() {
        Thread t = new Thread(new Runnable() {
            public void run() {
                try { loop(); } catch (InterruptedException ignored) {
                } catch (Throwable x) { SunClient.LOG.warn("[freeze] recorder stopped: " + x); }
            }
        }, "Sun freeze recorder");
        t.setDaemon(true);
        t.start();
    }

    private static void loop() throws InterruptedException {
        int count = 0, sample = 0;
        long frame = lastNs, gc = gcMs(), woke = System.nanoTime(), longestSleep = 0;
        String before = where();
        while (count < MOST) {
            Thread.sleep(50);
            long now = System.nanoTime();
            // this thread only sleeps 50 ms: far more means the whole game stood still, not just its main thread
            longestSleep = Math.max(longestSleep, (now - woke) / 1000000L);
            woke = now;
            long last = lastNs;
            if (last != frame) {
                long took = (last - frame) / 1000000L;
                if (sample > 0 || (took >= LIMIT_MS && longestSleep >= LIMIT_MS)) {
                    count++;
                    long gcNow = gcMs() - gc;
                    SunClient.LOG.warn("[freeze] over after about " + took + " ms. Before: " + before + ". Now: " + where()
                            + ". Memory clean-up took " + gcNow + " ms of it"
                            + (longestSleep >= LIMIT_MS ? "; the whole game stood still for " + longestSleep + " ms (memory clean-up or a busy computer)" : "") + ".");
                }
                frame = last;
                sample = 0;
                gc = gcMs();
                longestSleep = 0;
                before = where();
                continue;
            }
            long ms = (now - last) / 1000000L;
            if (sample < SAMPLES_MS.length && ms >= SAMPLES_MS[sample]) {
                while (sample < SAMPLES_MS.length && ms >= SAMPLES_MS[sample]) sample++;
                Thread g = game;
                StackTraceElement[] st = g.getStackTrace();
                if (lastNs == last) {                                // still the same frame: the picture is right
                    StringBuilder b = new StringBuilder("[freeze] no new frame for " + ms + " ms (" + where() + "), heap "
                            + ((Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()) >> 20) + " of " + (Runtime.getRuntime().maxMemory() >> 20) + " MB");
                    stack(b, g.getName(), g.getState(), st);
                    if (sample == 1 || sample == 2) server(b);
                    SunClient.LOG.warn(b.toString());
                }
            }
        }
    }

    /** Your own world's server thread: the game may be waiting for it. */
    private static void server(StringBuilder b) {
        for (Map.Entry<Thread, StackTraceElement[]> e : Thread.getAllStackTraces().entrySet())
            if (e.getKey().getName().equals("Server thread")) stack(b, "Server thread", e.getKey().getState(), e.getValue());
    }

    private static void stack(StringBuilder b, String name, Thread.State state, StackTraceElement[] st) {
        b.append("\n  ").append(name).append(" (").append(state).append(")");
        for (int i = 0; i < st.length && i < DEPTH; i++) b.append("\n    at ").append(st[i]);
    }

    private static long gcMs() {
        long ms = 0;
        for (GarbageCollectorMXBean g : ManagementFactory.getGarbageCollectorMXBeans()) ms += Math.max(0, g.getCollectionTime());
        return ms;
    }
}
