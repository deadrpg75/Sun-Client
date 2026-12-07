package bench;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Same steps and timings as the Forge copy: superflat creative world, 12 s warm-up, then forward / ground / sky. */
public final class Bench {
    private static final String[] VIEWS = {"forward", "ground", "sky"};
    private static final long VIEW_MS = 11000L;
    private static int phase = -1;
    private static long phaseStart, lastSample;
    private static int lastFps = -1;
    private static final List<Integer> samples = new ArrayList<Integer>();
    private static final StringBuilder report = new StringBuilder();

    private static float pitch(String v) { return "ground".equals(v) ? 90 : "sky".equals(v) ? -90 : 0; }

    public static void frame() {
        Minecraft mc = Minecraft.getMinecraft();
        long now = System.currentTimeMillis();
        if (phase == -1) {
            if (!(mc.currentScreen instanceof GuiMainMenu)) return;
            phase = 0;
            mc.gameSettings.limitFramerate = 260;
            mc.gameSettings.enableVsync = false;
            org.lwjgl.opengl.Display.setVSyncEnabled(false);
            mc.gameSettings.pauseOnLostFocus = false;
            mc.displayGuiScreen(null);
            WorldSettings info = new WorldSettings(4242L, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT);
            info.enableCommands();
            mc.launchIntegratedServer("loader-bench", "Loader Bench", info);
            return;
        }
        if (mc.theWorld == null || mc.thePlayer == null) return;
        if (phase == 0) { phase = 1; phaseStart = now; return; }
        if (phase == 1) {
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
        if (now - phaseStart > 2500 && now - lastSample >= 1000 && fps != lastFps) {
            lastSample = now;
            lastFps = fps;
            samples.add(fps);
        }
        if (now - phaseStart > VIEW_MS) {
            Collections.sort(samples);
            int median = samples.isEmpty() ? 0 : samples.get(samples.size() / 2);
            int sum = 0; for (int s : samples) sum += s;
            report.append(String.format("BENCH %-8s median %4d  avg %4d  min %4d  max %4d  (%d samples)%n", VIEWS[view], median,
                    samples.isEmpty() ? 0 : sum / samples.size(), samples.isEmpty() ? 0 : samples.get(0),
                    samples.isEmpty() ? 0 : samples.get(samples.size() - 1), samples.size()));
            phase++;
            phaseStart = now;
            reset();
            if (phase - 2 >= VIEWS.length) finish(mc);
        }
    }

    private static void reset() { lastFps = -1; lastSample = 0; samples.clear(); }

    private static void finish(Minecraft mc) {
        report.insert(0, "loader forge, display " + mc.displayWidth + "x" + mc.displayHeight + ", render distance " + mc.gameSettings.renderDistanceChunks + "\n");
        System.out.print(report);
        try {
            FileWriter w = new FileWriter(new File(mc.mcDataDir, "bench.txt"));
            w.write(report.toString());
            w.close();
        } catch (Exception ignored) {}
        mc.shutdown();
    }
}
