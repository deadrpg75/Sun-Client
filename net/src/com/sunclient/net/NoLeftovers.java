package com.sunclient.net;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Nothing of Sun Client keeps running after you close it. Helper programs it starts (the song reader on Windows,
 * "keep the display awake", file pickers) are ended together with it, and a shutdown that hangs is cut short.
 * Used by the launcher and by the game.
 */
public final class NoLeftovers {
    private NoLeftovers() {}

    private static final List<Process> HELPERS = new ArrayList<Process>();
    /** Closing a big world may take a while, so the game gets a full minute; the launcher sets less. */
    public static volatile int patienceMs = 60_000;

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            public void run() {
                Thread t = new Thread(new Runnable() {
                    public void run() {
                        try { Thread.sleep(patienceMs); } catch (InterruptedException e) { return; }
                        Runtime.getRuntime().halt(0);          // something hangs: don't stay behind as a hidden process
                    }
                }, "sun-exit-limit");
                t.setDaemon(true);
                t.start();
                endHelpers();
            }
        }, "sun-no-leftovers"));
    }

    /** Loads this class, which sets up the clean exit. */
    public static void guard() {}

    /** Remembers a helper program so it ends when this one does. */
    public static Process helper(Process p) {
        synchronized (HELPERS) {
            for (Iterator<Process> it = HELPERS.iterator(); it.hasNext(); ) if (!it.next().isAlive()) it.remove();
            HELPERS.add(p);
        }
        return p;
    }

    private static void endHelpers() {
        synchronized (HELPERS) {
            for (Process p : HELPERS) try { if (p.isAlive()) p.destroyForcibly(); } catch (Throwable ignored) {}
            HELPERS.clear();
        }
    }

    /** This program's process id, given to helpers that also check for themselves whether it is still there. */
    public static long pid() {
        String n = java.lang.management.ManagementFactory.getRuntimeMXBean().getName();
        try { return Long.parseLong(n.substring(0, n.indexOf('@'))); } catch (RuntimeException e) { return -1; }
    }
}
