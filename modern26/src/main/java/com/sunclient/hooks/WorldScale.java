package com.sunclient.hooks;

import com.sunclient.SunClient;
import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Solar Flare's "Shader resolution": with a shader pack on, the world is drawn smaller and scaled up with a sharpening
 * filter; the HUD and menus stay at full resolution. "Auto" picks the size that holds the chosen FPS.
 * WorldTarget (one per game version) does the drawing.
 */
public final class WorldScale {
    private static final float STEP = 0.05f, MIN = 0.5f;
    /** The share of a frame's time that shrinks with the number of pixels (measured with Bliss: about 0.6). */
    private static final double PIXELS = 0.6;

    private static float auto = 1f;
    private static final double[] TIMES = new double[1024];
    private static int n, lastWidth;
    private static double before;
    private static long last, windowStart, changed, raisedAt, wait = 10_000;
    private static float failed = 2f;

    private static Method packOn;
    private static Object irisApi;
    private static boolean looked, shaders;
    private static long shadersAt;

    private WorldScale() {}

    /** The size to draw the world at, 1 = the window's own. Called once per frame that draws a world, with the window's width in pixels. */
    public static float frame(int width) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime(), ms = now / 1_000_000;
        double t = (now - last) / 1e6;
        last = now;
        if (Boolean.getBoolean("sun.shaderbench") && ms - changed < 400 && t > 40) SunClient.LOG.info("Shader resolution: the change took {} ms", Math.round(t));
        if (!Modules.FPS_BOOST.on() || !shaders(ms)) { restart(ms); return 1f; }
        if (!Modules.FPS_BOOST.shaderResolution.is("Auto")) {
            restart(ms);
            try { return Integer.parseInt(Modules.FPS_BOOST.shaderResolution.get().replace("%", "")) / 100f; } catch (NumberFormatException e) { return 1f; }
        }
        // our menus are drawn at 2x on a Retina screen: the world keeps the pixels it had, only the menu gets sharper
        if (width != lastWidth) {
            if (lastWidth > 0) auto = Math.max(MIN / 2, Math.min(1f, auto * lastWidth / width));
            lastWidth = width;
            restart(ms);
        }
        if (mc.gui.screen() != null) { restart(ms); return auto; }
        // a world that is loading, a window in the background or a frame after a pause says nothing about the GPU
        if (!mc.isWindowActive() || t > 250) { restart(ms); return auto; }
        if (n < TIMES.length) TIMES[n++] = t;
        if (ms - windowStart < 1000 || n < 8) return auto;
        // the slow frames decide (one in twenty is slower), so the FPS asked for is a minimum and not an average;
        // the few beyond that are chunks loading or saving, not the shaders
        Arrays.sort(TIMES, 0, n);
        double slow = TIMES[(int) (n * 0.95)];
        // one slow second can be chunks arriving: the better of two in a row counts
        if (before > 0) decide(Math.min(slow, before), slow, ms, mc);
        before = slow;
        n = 0;
        windowStart = ms;
        return auto;
    }

    private static void decide(double frame, double newest, long ms, Minecraft mc) {
        float min = lastWidth > 2000 ? MIN / 2 : MIN;
        double fps = Modules.FPS_BOOST.shaderFps.get();
        // a frame limit below that can't be beaten by drawing less
        double limit = mc.options.framerateLimit().get() >= 260 ? 1000 : mc.options.framerateLimit().get();
        if (mc.options.enableVsync().get()) limit = Math.min(limit, 60);
        boolean limited = fps > limit * 0.88 && 1000 / frame > limit * 0.88;
        double goal = 1000 / Math.min(fps, limit * 0.88);
        if (ms - changed < 2500) return;
        if (frame > goal * 1.02) {
            float s = auto;
            while (s > min + 0.01f && predict(frame, s) > goal * 0.98) s -= STEP;
            if (s == auto) return;
            // a size that was tried and was too slow is left alone for longer each time
            if (ms - raisedAt < 15_000) { failed = auto; wait = Math.min(120_000, wait * 2); }
            set(s, frame, ms);
        } else if (auto < 1f && ms - changed > (auto + STEP >= failed - 0.01f ? wait : 8000)) {
            double now = Math.max(frame, newest);
            float s = Math.min(1f, auto + STEP);
            if (!limited && predict(now, s) > goal * 0.94) return;
            // far too small (it was measured while chunks were loading): go most of the way back at once
            while (!limited && s < 0.99f && s + STEP < failed - 0.01f && predict(now, s + STEP) < goal * 0.9) s += STEP;
            raisedAt = ms;
            set(s, frame, ms);
        }
    }

    private static double predict(double frame, float s) { return frame * (1 - PIXELS + PIXELS * (s * s) / (auto * auto)); }

    private static void set(float s, double frame, long ms) {
        float to = Math.round(Math.max(MIN / 2, Math.min(1f, s)) / STEP) * STEP;
        SunClient.LOG.info("Shader resolution: {}% -> {}% (slow frames: {} ms)", Math.round(auto * 100), Math.round(to * 100), Math.round(frame * 10) / 10.0);
        auto = to;
        changed = ms;
        before = 0;
    }

    private static void restart(long ms) { n = 0; before = 0; windowStart = ms; changed = Math.max(changed, ms - 1500); }

    /** Iris by name: it is another mod and may not be there. */
    private static boolean shaders(long ms) {
        if (!looked) {
            looked = true;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = api.getMethod("getInstance").invoke(null);
                packOn = api.getMethod("isShaderPackInUse");
            } catch (ReflectiveOperationException e) { packOn = null; }
        }
        if (packOn == null) return false;
        if (ms - shadersAt > 250) {
            shadersAt = ms;
            boolean was = shaders;
            try { shaders = (Boolean) packOn.invoke(irisApi); } catch (ReflectiveOperationException e) { shaders = false; }
            if (shaders && !was) changed = ms + 2000; // a pack that has just been loaded is slow at first
        }
        return shaders;
    }
}
