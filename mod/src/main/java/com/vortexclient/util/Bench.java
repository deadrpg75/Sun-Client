package com.vortexclient.util;

import com.vortexclient.VortexClient;
import com.vortexclient.gui.VortexMainMenu;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.io.File;
import java.io.FileWriter;

/**
 * FPS benchmark, only with -Dvortex.bench=true: makes (or reuses) a superflat creative world, unlocks the
 * frame rate, then records FPS for a few seconds each looking ahead, straight down and straight up.
 * Results go to the log and bench.txt in the instance, then the game quits.
 */
public final class Bench {
    public static boolean enabled() { return Boolean.getBoolean("vortex.bench"); }

    /** Server-like load: armored, enchanted, name-tagged player-sized mobs all around (like a duel lobby). */
    private static final boolean CROWD = Boolean.getBoolean("vortex.bench.crowd");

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
    private long lastSample;
    private static final String[] VIEWS = CROWD ? new String[]{"crowd"} : new String[]{"forward", "ground", "sky"};
    private static final float[] PITCH = {0, 90, -90};

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        long now = System.currentTimeMillis();
        if (phase == -1) {
            if (!(mc.currentScreen instanceof VortexMainMenu)) return;
            phase = 0;
            mc.gameSettings.limitFramerate = 260;          // unlimited
            mc.gameSettings.enableVsync = false;
            org.lwjgl.opengl.Display.setVSyncEnabled(false);
            mc.gameSettings.pauseOnLostFocus = false;
            com.vortexclient.module.mods.Performance perf = com.vortexclient.module.mods.Performance.INSTANCE;
            if (perf != null) perf.unfocusedFps.set(0.0);      // the test window isn't in front
            mc.displayGuiScreen(null);
            net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(4242L,
                    net.minecraft.world.WorldSettings.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.FLAT);
            ws.enableCommands();
            mc.launchIntegratedServer(CROWD ? "vortex-bench-crowd" : "vortex-bench", "Vortex Bench", ws);
            return;
        }
        if (mc.theWorld == null || mc.thePlayer == null) return;
        if (phase == 0) {                                            // world just loaded
            phase = 1;
            phaseStart = now;
            if (CROWD) spawnCrowd();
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
        mc.thePlayer.rotationPitch = PITCH[view];
        mc.thePlayer.prevRotationPitch = PITCH[view];
        int fps = Minecraft.getDebugFPS();
        if (now - phaseStart > 2500 && now - lastSample >= 1000 && fps != lastFps) {   // skip 2.5 s settle per view
            lastSample = now;
            lastFps = fps;
            min = Math.min(min, fps); max = Math.max(max, fps); sum += fps; n++;
        }
        if (now - phaseStart > (CROWD ? 30000 : 11000)) {
            String line = String.format("BENCH %-8s avg %4d  min %4d  max %4d  (%d samples)", VIEWS[view], n == 0 ? 0 : sum / n, n == 0 ? 0 : min, max, n);
            VortexClient.LOG.info(line);
            report.append(line).append('\n');
            phase++;
            phaseStart = now;
            reset();
            if (phase - 2 >= VIEWS.length) finish();
        }
    }

    private void reset() { min = Integer.MAX_VALUE; max = 0; sum = 0; n = 0; lastFps = -1; lastSample = 0; }

    private void finish() {
        report.insert(0, "display " + mc.displayWidth + "x" + mc.displayHeight + ", render distance " + mc.gameSettings.renderDistanceChunks
                + ", retina " + Retina.enabled() + "\n");
        try {
            FileWriter w = new FileWriter(new File(mc.mcDataDir, "bench.txt"));
            w.write(report.toString());
            w.close();
        } catch (Exception ignored) {}
        mc.shutdown();
    }
}
