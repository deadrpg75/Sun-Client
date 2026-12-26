package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.live.LiveMods;
import com.sunclient.live.NeedsRestart;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.util.*;

/**
 * Test only (-Dsun.livetest=<folder with mod jars>, with an open world): adds every jar to the running game, takes it out and
 * adds it again, with pictures in between. Lines start with [livetest]. Jars that belong together go into a sub folder.
 */
final class LiveTest {
    private LiveTest() {}
    static final boolean ON = System.getProperty("sun.livetest") != null;
    private static int t;
    private static Thread work;
    private static final Deque<Runnable> STEPS = new ArrayDeque<>();
    private static volatile boolean busy;

    static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null || t++ < 100) return;
        if (t == 101) {
            File[] all = new File(System.getProperty("sun.livetest")).listFiles();
            Arrays.sort(all);
            say(mc, "live mods: " + LiveMods.unavailable());
            for (File f : all) {
                File v1 = new File(f, "v1"), v2 = new File(f, "v2");
                if (v1.isDirectory() && v2.isDirectory()) {                 // one mod in two versions: the second comes in where the first was
                    List<File> a = List.of(Objects.requireNonNull(v1.listFiles((d, n) -> n.endsWith(".jar")))), b = List.of(Objects.requireNonNull(v2.listFiles((d, n) -> n.endsWith(".jar"))));
                    step(mc, f, "add v1", () -> LiveMods.add(a));
                    step(mc, f, "remove v1", () -> LiveMods.remove(a));
                    step(mc, f, "add v2", () -> LiveMods.add(b));
                    step(mc, f, "remove v2", () -> LiveMods.remove(b));
                    step(mc, f, "add v1 again", () -> LiveMods.add(a));
                    continue;
                }
                List<File> jars = f.isDirectory() ? List.of(Objects.requireNonNull(f.listFiles((d, n) -> n.endsWith(".jar")))) : f.getName().endsWith(".jar") ? List.of(f) : List.of();
                if (jars.isEmpty()) continue;
                step(mc, f, "add", () -> LiveMods.add(jars));
                step(mc, f, "remove", () -> LiveMods.remove(jars));
                step(mc, f, "add again", () -> LiveMods.add(jars));
                step(mc, f, "remove again", () -> LiveMods.remove(jars));
            }
        }
        if (busy || t % 12 != 0) return;
        Runnable next = STEPS.poll();
        if (next == null) { say(mc, "finished"); mc.stop(); return; }
        next.run();
    }

    private interface Job { void run() throws NeedsRestart; }
    private static void step(Minecraft mc, File f, String what, Job j) {
        STEPS.add(() -> {
            busy = true;
            work = new Thread(() -> {
                long from = System.nanoTime();
                String how = "ok";
                try { j.run(); } catch (NeedsRestart e) { how = "restart: " + e.getMessage(); } catch (Throwable e) { how = "FAILED " + e; }
                say(mc, f.getName() + " " + what + ": " + how + " (" + (System.nanoTime() - from) / 1000000 + " ms)");
                busy = false;
            }, "live test");
            work.start();
        });
        STEPS.add(() -> AutoTest.shot(mc, "live_" + f.getName().replaceAll("[-_.].*", "") + "_" + what.replace(' ', '_')));
    }
    private static void say(Minecraft mc, String s) { SunClient.LOG.info("[livetest] {}", s); }
}
