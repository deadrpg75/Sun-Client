package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;
import com.sunclient.gui.SunMainMenu;
import com.sunclient.module.Presets;
import com.sunclient.module.mods.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Finds the fastest settings on this computer, with -Dsun.fpsfind=true (the launcher's "Find my best settings").
 * In a test world with the benchmark scene it measures FPS looking ahead and while turning, then tries one change
 * at a time on top of the Max FPS preset and keeps a change only when it is faster. Every stage goes to
 * fpsfind.txt in the instance; the winning settings are saved (options.txt, OptiFine, Solar), then the game quits.
 * Render distance stays at the preset's (8, or 6 on built-in graphics); other distances are measured for the report only.
 */
public final class FpsFinder {
    public static boolean enabled() { return Boolean.getBoolean("sun.fpsfind"); }

    /** One thing to try: apply(true) switches to the candidate, apply(false) puts the old value back. */
    private interface Change { void apply(boolean on); }

    private static final class Step {
        final String name; final Change change; final boolean infoOnly;
        Step(String name, Change change, boolean infoOnly) { this.name = name; this.change = change; this.infoOnly = infoOnly; }
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final long viewMs = Long.getLong("sun.fpsfind.ms", 4000L);
    private final List<Step> steps = new ArrayList<Step>();
    private final StringBuilder report = new StringBuilder();
    private int phase, index, view;
    private boolean applied, pauseWas = true;
    private Double unfocusedWas;
    private double firstWin = -1;
    private long since;
    private final List<Integer> samples = new ArrayList<Integer>();
    private long lastSample;
    private double forward, turning, best;
    private String status = "Starting";

    private long ms() { return (System.currentTimeMillis() - since); }
    private void restart() { since = System.currentTimeMillis(); }

    private void line(String s) {
        report.append(s).append('\n');
        SunClient.LOG.info("FpsFinder: {}", s);
    }

    // ------------------------------------------------------------------ the changes

    private static void of(String field, Object value) {
        try {
            java.lang.reflect.Field f = GameSettings.class.getField(field);
            GameSettings gs = Minecraft.getMinecraft().gameSettings;
            if (f.getType() == boolean.class) f.setBoolean(gs, (Boolean) value);
            else if (f.getType() == int.class) f.setInt(gs, (Integer) value);
            else if (f.getType() == float.class) f.setFloat(gs, ((Number) value).floatValue());
            else if (f.getType() == double.class) f.setDouble(gs, ((Number) value).doubleValue());
        } catch (Throwable ignored) {}                     // no OptiFine, or no such option
    }

    private static Object ofGet(String field) {
        try { return GameSettings.class.getField(field).get(Minecraft.getMinecraft().gameSettings); }
        catch (Throwable t) { return null; }
    }

    private static boolean hasOptiFine() { return ofGet("ofFastRender") != null; }

    private void reloadRenderers() { if (mc.renderGlobal != null) mc.renderGlobal.loadRenderers(); }

    /** A boolean OptiFine option flipped from whatever it is now. */
    private Step ofToggle(final String label, final String field, final boolean reload) {
        final Object was = ofGet(field);
        if (!(was instanceof Boolean)) return null;
        return new Step(label + (((Boolean) was) ? " off" : " on"), on -> {
            of(field, on != (Boolean) was);
            if (reload) reloadRenderers();
        }, false);
    }

    private void buildSteps() {
        final GameSettings gs = mc.gameSettings;
        final boolean fbo = gs.fboEnable, vbo = gs.useVbo;
        steps.add(new Step(fbo ? "Framebuffer off" : "Framebuffer on", on -> gs.fboEnable = on != fbo, false));
        steps.add(new Step(vbo ? "VBOs off" : "VBOs on", on -> { gs.useVbo = on != vbo; reloadRenderers(); }, false));
        if (hasOptiFine()) {
            String[][] t = {
                    {"Fast Render", "ofFastRender", "1"}, {"Render Regions", "ofRenderRegions", "1"},
                    {"Fast Math", "ofFastMath", "0"}, {"Smart Animations", "ofSmartAnimations", "0"},
                    {"Lazy Chunk Loading", "ofLazyChunkLoading", "1"}, {"Smooth FPS", "ofSmoothFps", "0"},
            };
            for (String[] x : t) { Step s = ofToggle(x[0], x[1], x[2].equals("1")); if (s != null) steps.add(s); }
            final Object cu = ofGet("ofChunkUpdates");
            if (cu instanceof Integer) for (final int n : new int[]{2, 3}) if ((Integer) cu != n)
                steps.add(new Step("Chunk updates " + n, on -> of("ofChunkUpdates", on ? n : (Integer) cu), false));
        }
        final Performance perf = Performance.INSTANCE;
        if (perf != null) {
            final boolean cache = perf.hudCache.get();
            steps.add(new Step(cache ? "HUD caching off" : "HUD caching on", on -> perf.hudCache.set(on != cache), false));
            final double rate = perf.hudRefresh.get();
            for (final double r : new double[]{30, 144}) if (rate != r)
                steps.add(new Step("HUD refresh " + (int) r + " fps", on -> perf.hudRefresh.set(on ? r : rate), false));
        }
        final int rd = gs.renderDistanceChunks;
        for (final int d : new int[]{4, 6, 8, 10, 12}) if (d != rd) steps.add(new Step("Render distance " + d + " (for the report)", on -> {
            gs.renderDistanceChunks = on ? d : rd;
            reloadRenderers();
        }, true));
        if (perf != null && perf.worldResolution.getInt() >= 100) {   // a softer world for more FPS: your call, so report only
            for (final int pct : new int[]{75, 50}) steps.add(new Step("World resolution " + pct + "% (for the report)",
                    on -> perf.worldResolution.set(on ? (double) pct : 100.0), true));
        }
    }

    // ------------------------------------------------------------------ measuring

    /** Looks ahead (view 0) then turns slowly (view 1); true when both are measured into forward / turning. */
    private boolean measure() {
        if (mc.thePlayer == null) return false;
        long t = ms();
        float yaw = view == 1 ? (t * 0.09f) % 360 : 0;        // a slow full turn, like looking around in a fight
        mc.thePlayer.rotationYaw = mc.thePlayer.prevRotationYaw = yaw;
        mc.thePlayer.rotationPitch = mc.thePlayer.prevRotationPitch = 4;
        int fps = Minecraft.getDebugFPS();
        long now = System.currentTimeMillis();
        if (t > 1500 && now - lastSample >= 1000) { lastSample = now; samples.add(fps); }   // 1.5 s settle
        if (t < viewMs) return false;
        Collections.sort(samples);
        int median = samples.isEmpty() ? 0 : samples.get(samples.size() / 2);
        samples.clear();
        lastSample = 0;
        if (view == 0) forward = median; else turning = median;
        restart();
        if (view == 0) { view = 1; return false; }
        view = 0;
        return true;
    }

    private double score() { return (forward * 2 + turning) / 3; }   // looking ahead matters most in PvP

    private String result(String what) {
        return String.format("%-38s forward %5.0f   turning %5.0f   score %5.0f", what, forward, turning, score());
    }

    // ------------------------------------------------------------------ steps

    @SubscribeEvent
    public void onRender(TickEvent.RenderTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        if (phase > 0 && phase < 9 && mc.theWorld != null) drawStatus();
        switch (phase) {
            case 0: {                                   // title screen → bench world
                if (!(mc.currentScreen instanceof SunMainMenu)) { restart(); return; }
                if (ms() < 2000) return;
                GameSettings gs = mc.gameSettings;
                gs.limitFramerate = 260;
                gs.enableVsync = false;
                org.lwjgl.opengl.Display.setVSyncEnabled(false);
                pauseWas = gs.pauseOnLostFocus;
                gs.pauseOnLostFocus = false;
                if (Performance.INSTANCE != null) {           // the test must not throttle itself if the window loses focus
                    unfocusedWas = Performance.INSTANCE.unfocusedFps.get();
                    Performance.INSTANCE.unfocusedFps.set(0.0);
                }
                mc.displayGuiScreen(null);
                net.minecraft.world.WorldSettings ws = new net.minecraft.world.WorldSettings(4242L,
                        net.minecraft.world.WorldSettings.GameType.CREATIVE, false, false, net.minecraft.world.WorldType.FLAT);
                ws.enableCommands();
                mc.launchIntegratedServer("sun-fpsfind", "Sun FPS Finder", ws);
                status = "Loading the test world";
                phase = 1; restart();
                return;
            }
            case 1: {                                   // world loaded: scene, then let chunks build
                if (mc.theWorld == null || mc.thePlayer == null) { restart(); return; }
                if (ms() < 1500) return;
                for (String c : Bench.sceneCommands()) mc.thePlayer.sendChatMessage(c);
                mc.thePlayer.sendChatMessage("/time set 6000");
                mc.thePlayer.sendChatMessage("/gamerule doDaylightCycle false");
                status = "Building the test scene";
                phase = 2; restart();
                return;
            }
            case 2: {                                   // warm up
                mc.thePlayer.rotationYaw = 0; mc.thePlayer.rotationPitch = 4;
                if (ms() < 10000) return;
                mc.ingameGUI.getChatGUI().clearChatMessages();
                line("Sun Client FPS finder, " + mc.displayWidth + "x" + mc.displayHeight + ", " + org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER)
                        + ", OptiFine " + (hasOptiFine() ? "yes" : "no") + ", Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name"));
                line("");
                status = "Measuring your current settings";
                phase = 3; restart();
                return;
            }
            case 3: {                                   // stage 1: the settings you had
                if (!measure()) return;
                line(result("1. Your settings"));
                Presets.apply(Presets.MAX_FPS);
                mc.gameSettings.renderDistanceChunks = 8;
                reloadRenderers();
                status = "Measuring the Max FPS preset";
                phase = 4; restart();
                return;
            }
            case 4: {                                   // stage 2: Max FPS preset
                if (ms() < 3000) return;                // renderers rebuilt
                if (!measure()) return;
                best = score();
                line(result("2. Max FPS preset"));
                buildSteps();
                index = 0;
                phase = 5; restart();
                return;
            }
            case 5: {                                   // try each change
                if (index >= steps.size()) { phase = 8; return; }
                Step s = steps.get(index);
                if (!applied) { applied = true; s.change.apply(true); status = "Trying: " + s.name; restart(); }
                if (ms() < 2500) return;                // settle after the change
                phase = 6; restart();
                return;
            }
            case 6: {
                if (!measure()) return;
                Step s = steps.get(index);
                double sc = score();
                int n = index + 3;
                if (s.infoOnly) {
                    line(result(n + ". " + s.name) + "   (not kept)");
                    s.change.apply(false);
                } else if (sc > best * 1.03 && firstWin < 0) {   // looks faster: measure once more before believing it
                    firstWin = sc;
                    restart();
                    return;
                } else if (sc > best * 1.03) {          // faster twice: a real gain, not noise
                    double avg = (sc + firstWin) / 2;
                    line(result(n + ". " + s.name) + String.format("   KEPT (%+.0f%%, checked twice)", (avg / best - 1) * 100));
                    best = avg;
                } else {
                    line(result(n + ". " + s.name) + String.format("   undone (%+.0f%%)", (sc / best - 1) * 100));
                    s.change.apply(false);
                }
                index++;
                applied = false;
                firstWin = -1;
                phase = 5; restart();
                return;
            }
            case 8: {                                   // final check with everything kept
                reloadRenderers();
                status = "Checking the final settings";
                phase = 9; restart();
                return;
            }
            case 9: {
                if (ms() < 3000) return;
                if (!measure()) return;
                line("");
                line(result("Best settings (saved)"));
                mc.gameSettings.pauseOnLostFocus = pauseWas;     // only the tested settings change
                if (Performance.INSTANCE != null && unfocusedWas != null) Performance.INSTANCE.unfocusedFps.set(unfocusedWas);
                try {
                    mc.gameSettings.saveOptions();
                    SunClient.config.save(SunClient.modules);
                } catch (Throwable t) { line("Couldn't save the settings: " + t); }
                try {
                    Writer w = new OutputStreamWriter(new FileOutputStream(new File(mc.mcDataDir, "fpsfind.txt")), "UTF-8");
                    w.write(report.toString());
                    w.close();
                } catch (Exception x) { SunClient.LOG.error("FpsFinder: report", x); }
                phase = 10;
                mc.shutdown();
                return;
            }
            default:
        }
    }

    /** A small line at the top so whoever watches knows what's going on. */
    private void drawStatus() {
        net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(mc);
        String s = "Sun Client is finding your best settings (" + Math.min(index + 2, steps.size() + 2) + "/" + Math.max(steps.size() + 2, 2) + "): " + status;
        net.minecraft.client.renderer.GlStateManager.enableBlend();
        mc.fontRendererObj.drawStringWithShadow(s, (sr.getScaledWidth() - mc.fontRendererObj.getStringWidth(s)) / 2f, 6, 0xFFE8A33D);
    }
}
