package com.sunclient.util;

import java.util.HashMap;
import java.util.Map;

/** Test tool (-Dsun.bench.sample=true): samples the game thread's stack and writes them, collapsed, to bench-stacks.txt. */
final class StackSampler {
    private static volatile Thread running;
    private static final Map<String, Integer> COUNTS = new HashMap<String, Integer>();

    private StackSampler() {}

    /** Call on the game thread. */
    static void start(final String label) {
        final Thread game = Thread.currentThread();
        Thread t = new Thread(new Runnable() {
            public void run() {
                while (running == Thread.currentThread()) {
                    StackTraceElement[] st = game.getStackTrace();
                    StringBuilder b = new StringBuilder(label);
                    for (int i = st.length - 1; i >= 0; i--) b.append(';').append(st[i].getClassName()).append('.').append(st[i].getMethodName());
                    String k = b.toString();
                    synchronized (COUNTS) { Integer n = COUNTS.get(k); COUNTS.put(k, n == null ? 1 : n + 1); }
                    try { Thread.sleep(3); } catch (InterruptedException e) { return; }
                }
            }
        }, "Sun bench sampler");
        t.setDaemon(true);
        running = t;
        t.start();
    }

    static void stop() {
        if (running == null) return;
        running = null;
        try {
            java.io.Writer w = new java.io.FileWriter(new java.io.File(net.minecraft.client.Minecraft.getMinecraft().mcDataDir, "bench-stacks.txt"));
            synchronized (COUNTS) { for (Map.Entry<String, Integer> e : COUNTS.entrySet()) w.write(e.getKey() + " " + e.getValue() + "\n"); }
            w.close();
        } catch (Exception ignored) {}
    }
}
