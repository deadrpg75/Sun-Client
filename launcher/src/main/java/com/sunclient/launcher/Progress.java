package com.sunclient.launcher;

/**
 * How far a setup or a start is, for the Play button and the note next to it. The steps have fixed shares of the bar
 * (Java, libraries, the game, its sounds and languages, mods); inside a step it follows files or bytes. One at a time:
 * Instances.setup is synchronized and Play waits for it. Only downloads of the run itself count (its thread and the
 * threads it starts), not the pictures the launcher loads meanwhile.
 */
final class Progress {
    private Progress() {}

    /** What is happening, in words ("Downloading Java 21"); null when nothing runs. */
    static volatile String label;
    /** 0..1 over everything; never goes back during one run. */
    static volatile float frac;
    /** Something is really being downloaded (a normal start only checks files). */
    static volatile boolean downloading;
    /** Who it is for (an instance id), and when it began. */
    static volatile String instance = "";
    static volatile long since;
    /** Repaints the launcher; called from worker threads, at most every 100 ms. */
    static volatile Runnable changed;

    private static volatile float from, to;
    private static volatile Thread bytes;
    private static volatile long all;                       // many files at once: bytes to get, and so far
    private static final java.util.concurrent.atomic.AtomicLong got = new java.util.concurrent.atomic.AtomicLong();
    private static volatile long told;
    private static volatile float base;                     // mod updates come first and take most of the bar; the steps share the rest
    private static volatile Object run;
    private static final InheritableThreadLocal<Object> mine = new InheritableThreadLocal<Object>();

    static synchronized void begin(String instanceId) {
        instance = instanceId;
        since = System.currentTimeMillis();
        from = to = frac = base = 0;
        mine.set(run = new Object());
        downloading = false;
        bytes = null;
        all = 0;
        label = "Getting ready";
        tell(true);
    }

    static synchronized void end() {
        label = null;
        bytes = null;
        downloading = false;
        tell(true);
    }

    static boolean active() { return label != null; }

    /** A step that takes the bar from a to b; its progress is set with {@link #at}. */
    static void stage(String what, float a, float b) {
        if (label == null || mine.get() != run) return;
        label = what;
        from = a; to = b;
        bytes = null;
        all = 0;
        at(0);
    }

    /** Same, for many files fetched by several threads: follows their bytes together ({@code total} = what is missing). */
    static void files(String what, float a, float b, long total) {
        stage(what, a, b);
        got.set(0);
        all = total;
    }

    /** Mod updates before the game starts: from here on the steps only share what is left of the bar. */
    static void mods(long total) {
        if (label == null || mine.get() != run) return;
        files("Updating mods", 0, 0.8f, total);
    }
    static void modsDone() {
        if (label == null || mine.get() != run) return;
        at(1);
        from = to = 0;
        all = 0;
        base = 0.8f;
    }

    /** Same, for one big file fetched on this thread: follows its bytes. */
    static void file(String what, float a, float b) {
        stage(what, a, b);
        bytes = Thread.currentThread();
    }

    /** How far the current step is, 0..1. */
    static void at(float k) {
        if (label == null || mine.get() != run) return;
        float f = base + (1 - base) * (from + (to - from) * Math.max(0, Math.min(1, k)));
        if (f > frac) frac = f;
        tell(false);
    }

    static void at(int n, int of) { if (of > 0) at(n / (float) of); }

    /** From Http: a file is being fetched ({@code n} more bytes; {@code total} -1 = the server didn't say). */
    static void fetched(int n, long read, long total) {
        if (label == null || mine.get() != run) return;
        if (!downloading) { downloading = true; tell(true); }
        if (all > 0) at((float) ((double) got.addAndGet(n) / all));
        else if (total > 0 && bytes == Thread.currentThread()) at((float) ((double) read / total));
    }

    private static void tell(boolean now) {
        Runnable r = changed;
        long t = System.currentTimeMillis();
        if (r == null || (!now && t - told < 100)) return;
        told = t;
        r.run();
    }
}
