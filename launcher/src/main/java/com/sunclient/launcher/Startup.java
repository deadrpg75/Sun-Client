package com.sunclient.launcher;

/** -Dsun.startup=<epoch ms of the click>: prints how long after it each stage of opening the window was reached. */
final class Startup {
    private Startup() {}

    private static final long FROM = Long.getLong("sun.startup", 0);
    private static boolean painted;

    static void mark(String stage) {
        if (FROM > 0) System.out.println("[startup] " + (System.currentTimeMillis() - FROM) + " ms  " + stage);
    }

    /** The window's first complete picture. */
    static void painted() {
        if (painted) return;
        painted = true;
        mark("first picture");
        if (FROM > 0 && Boolean.getBoolean("sun.startup.quit")) new Thread(() -> {
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            System.exit(0);
        }).start();
    }
}
