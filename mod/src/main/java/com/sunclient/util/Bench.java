package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.gui.SunMainMenu;
import net.minecraft.client.Minecraft;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;

import java.io.File;
import java.io.FileWriter;

/**
 * FPS benchmark, only with -Dsun.bench=true: makes (or reuses) a superflat creative world, unlocks the
 * frame rate, then records FPS for a few seconds each looking ahead, straight down and straight up.
 * Results go to the log and bench.txt in the instance, then the game quits.
 */
public final class Bench {
    public static boolean enabled() { return Boolean.getBoolean("sun.bench"); }

    /** Server-like load: armored, enchanted, name-tagged player-sized mobs all around (like a duel lobby). */
    private static final boolean CROWD = Boolean.getBoolean("sun.bench.crowd");

    /** "Forward with some elements in sight": houses, trees, walls, water and a few armored players in front. */
    /** -Dsun.bench.fullscreen=N: in the bench world, switch fullscreen N times (3 s apart) and quit. */
    private static final int FS_TEST = Integer.getInteger("sun.bench.fullscreen", 0);
    private int toggles;
    private static final boolean SCENE = Boolean.getBoolean("sun.bench.scene");

    private void buildScene() {
        for (String cmd : sceneCommands()) mc.thePlayer.sendChatMessage(cmd);
    }

    /** The bench scene as commands, relative to the player (also used by FpsFinder). */
    static java.util.List<String> sceneCommands() {
        java.util.List<String> c = new java.util.ArrayList<String>();
        for (int i = 0; i < 6; i++) {                                // houses: planks shell, glass windows, roof
            int x = -30 + i * 11, z = 14 + (i % 2) * 8;
            c.add(String.format("/fill ~%d ~ ~%d ~%d ~4 ~%d planks 0 hollow", x, z, x + 6, z + 6));
            c.add(String.format("/fill ~%d ~1 ~%d ~%d ~2 ~%d glass", x + 2, z, x + 4, z));
            c.add(String.format("/fill ~%d ~5 ~%d ~%d ~5 ~%d stonebrick", x - 1, z - 1, x + 7, z + 7));
        }
        for (int i = 0; i < 8; i++) {                                // trees
            int x = -26 + i * 8, z = 32 + (i % 3) * 3;
            c.add(String.format("/fill ~%d ~3 ~%d ~%d ~6 ~%d leaves", x - 2, z - 2, x + 2, z + 2));
            c.add(String.format("/fill ~%d ~ ~%d ~%d ~5 ~%d log", x, z, x, z));
        }
        c.add("/fill ~-20 ~ ~44 ~20 ~6 ~44 cobblestone");               // wall far back
        c.add("/fill ~-6 ~-1 ~6 ~6 ~-1 ~10 water");                     // pool in front (animated)
        String armor = "Equipment:[{id:diamond_sword},{id:diamond_boots},{id:iron_leggings},{id:diamond_chestplate},{id:diamond_helmet}]";
        for (int i = 0; i < 8; i++) {
            c.add(String.format(java.util.Locale.ROOT, "/summon Zombie ~%d ~ ~%d {NoAI:1,PersistenceRequired:1,CustomName:\"Player%d\",CustomNameVisible:1,%s}",
                    -14 + i * 4, 4 + (i % 2) * 3, i, armor));
        }
        return c;
    }

    private void spawnCrowd() {
        String armor = "Equipment:[{id:diamond_sword,tag:{ench:[{id:16,lvl:5}]}},{id:diamond_boots,tag:{ench:[{id:0,lvl:4}]}},"
                + "{id:diamond_leggings,tag:{ench:[{id:0,lvl:4}]}},{id:diamond_chestplate,tag:{ench:[{id:0,lvl:4}]}},{id:diamond_helmet,tag:{ench:[{id:0,lvl:4}]}}]";
        int n = 0;
        for (int ring = 0; ring < 3; ring++) {
            for (int i = 0; i < 10; i++) {
                double a = Math.PI * 2 * i / 10 + ring * 0.3, r = 4 + ring * 5;
                String cmd = String.format(java.util.Locale.ROOT, "/summon Zombie ~%.1f ~ ~%.1f {NoAI:1,PersistenceRequired:1,CustomName:\"Player%d\",CustomNameVisible:1,%s}",
                        Math.sin(a) * r, Math.cos(a) * r + 8, n++, armor);
                mc.thePlayer.sendChatMessage(cmd);
            }
        }
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private int phase = -1;
    private long phaseStart;
    private final StringBuilder report = new StringBuilder();
    private int min = Integer.MAX_VALUE, max, sum, n, lastFps = -1;
    private final java.util.List<Integer> samples = new java.util.ArrayList<Integer>();
    private static final long VIEW_MS = Long.getLong("sun.bench.viewMs", 11000L);
    private long lastSample;
    private static final String[] VIEWS = CROWD ? new String[]{"crowd"}
            : System.getProperty("sun.bench.views", "forward,ground,sky").split(",");
    private static float pitch(String view) { return "ground".equals(view) ? 90 : "sky".equals(view) ? -90 : 0; }

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        long now = System.currentTimeMillis();
        if (phase == -1) {
            if (!(mc.currentScreen instanceof SunMainMenu)) return;
            phase = 0;
            mc.gameSettings.limitFramerate = 260;          // unlimited
            mc.gameSettings.enableVsync = false;
            org.lwjgl.opengl.Display.setVSyncEnabled(false);
            mc.gameSettings.pauseOnLostFocus = false;
            com.sunclient.module.mods.Performance perf = com.sunclient.module.mods.Performance.INSTANCE;
            if (perf != null) perf.unfocusedFps.set(0.0);      // the test window isn't in front
            mc.displayGuiScreen(null);
            net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(4242L,
                    net.minecraft.world.WorldSettings.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.FLAT);
            ws.enableCommands();
            mc.launchIntegratedServer(CROWD ? "sun-bench-crowd" : SCENE ? "sun-bench-scene" : "sun-bench", "Sun Bench", ws);
            return;
        }
        if (mc.theWorld == null || mc.thePlayer == null) return;
        if (phase == 0) {                                            // world just loaded
            phase = 1;
            phaseStart = now;
            if (CROWD) spawnCrowd();
            if (SCENE) buildScene();
            return;
        }
        if (phase == 1 && FS_TEST > 0) {                             // fullscreen stress test: toggle, then quit
            if (now - phaseStart > 3000) {
                phaseStart = now;
                if (toggles++ >= FS_TEST) { SunClient.LOG.info("FSTEST done, {} toggles", FS_TEST); mc.shutdown(); return; }
                SunClient.LOG.info("FSTEST toggle {}", toggles);
                mc.toggleFullscreen();
            }
            return;
        }
        if (phase == 1) {                                            // warm up: let chunks build
            mc.thePlayer.rotationPitch = 0;
            if (now - phaseStart > 12000) { phase = 2; phaseStart = now; reset(); }
            return;
        }
        int view = phase - 2;
        if (view >= VIEWS.length) return;
        mc.thePlayer.rotationYaw = 0;
        mc.thePlayer.rotationPitch = pitch(VIEWS[view]);
        mc.thePlayer.prevRotationPitch = pitch(VIEWS[view]);
        int fps = Minecraft.getDebugFPS();
        if (now - phaseStart > 2500 && now - lastSample >= 1000 && fps != lastFps) {   // skip 2.5 s settle per view
            lastSample = now;
            lastFps = fps;
            min = Math.min(min, fps); max = Math.max(max, fps); sum += fps; n++;
            samples.add(fps);
        }
        if (now - phaseStart > (CROWD ? 30000 : VIEW_MS)) {
            java.util.Collections.sort(samples);
            int median = samples.isEmpty() ? 0 : samples.get(samples.size() / 2);
            String line = String.format("BENCH %-8s median %4d  avg %4d  min %4d  max %4d  (%d samples)", VIEWS[view], median, n == 0 ? 0 : sum / n, n == 0 ? 0 : min, max, n);
            SunClient.LOG.info(line);
            report.append(line).append('\n');
            phase++;
            phaseStart = now;
            reset();
            if (phase - 2 >= VIEWS.length) finish();
        }
    }

    private void reset() { min = Integer.MAX_VALUE; max = 0; sum = 0; n = 0; lastFps = -1; lastSample = 0; samples.clear(); }

    private void finish() {
        report.insert(0, "display " + mc.displayWidth + "x" + mc.displayHeight + ", render distance " + mc.gameSettings.renderDistanceChunks
                + ", retina " + Retina.enabled() + ", scale " + Retina.scale() + (SCENE ? ", scene" : "") + "\n");
        try {
            FileWriter w = new FileWriter(new File(mc.mcDataDir, "bench.txt"));
            w.write(report.toString());
            w.close();
        } catch (Exception ignored) {}
        mc.shutdown();
    }
}
