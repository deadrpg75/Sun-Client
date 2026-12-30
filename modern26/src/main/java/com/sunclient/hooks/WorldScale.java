package com.sunclient.hooks;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;

import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * How big the world is drawn. Retina "Menus only" draws it at half the window's pixels (1x) under a sharp HUD.
 * Solar Flare's "Shader resolution": with a shader pack on, the world is drawn smaller and scaled up with a sharpening
 * filter; the HUD and menus stay at full resolution. "Auto" picks the size that holds the chosen FPS.
 * WorldTarget (one per game version) does the drawing.
 */
public final class WorldScale {
    private static final float STEP = 0.05f, MIN = 0.5f, SHARP = 0.75f;
    /** The share of a frame's time that shrinks with the number of pixels (measured with Bliss: about 0.6). */
    private static final double PIXELS = 0.6;

    /** The size in use, as a share of {@link #base}. */
    private static float auto = 1f;
    /** Auto never goes below this: half the pixels on a Retina picture, but at least three quarters of the window's plain width. */
    private static float min = MIN;
    /** The width the world has at 100%, in pixels. */
    private static int base;
    private static final double[] TIMES = new double[1024];
    private static int n, slowSeconds, easySeconds;
    private static double slowest, easiest;      // the best second of a slow stretch, the worst of an easy one
    private static long last, windowStart, quietUntil;
    private static boolean screenWas;
    private static float failed = 2f;
    private static Object world;
    private static String key = "";

    private static Method packOn;
    private static Object irisApi;
    private static boolean looked, shaders;
    private static Method packName;
    private static long shadersAt;

    private WorldScale() {}

    /** The size to draw the world at, 1 = the window's own. Called once per frame that draws a world, with the window's width in pixels. */
    public static float frame(int width) {
        return RetinaSwitch.halfWorld() ? shaderSize(width / 2) / 2 : shaderSize(width);
    }

    private static float shaderSize(int width) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime(), ms = now / 1_000_000;
        double t = (now - last) / 1e6;
        last = now;
        if (!Modules.FPS_BOOST.on() || !shaders(ms)) { restart(ms); world = null; return 1f; }
        if (!Modules.FPS_BOOST.shaderResolution.is("Auto")) {
            restart(ms);
            world = null;
            try { return Integer.parseInt(Modules.FPS_BOOST.shaderResolution.get().replace("%", "")) / 100f; } catch (NumberFormatException e) { return 1f; }
        }
        // Every change makes the shader pack build its buffers and its light again, which can be seen. So the size is
        // remembered between sessions, goes down once and far enough, and only goes up where nobody is looking.
        String k = pack() + "|" + Math.round(Modules.FPS_BOOST.shaderFps.get()) + "|sharp";
        boolean screen = mc.gui.screen() != null;
        if (!k.equals(key) || width != base) {
            key = k;
            base = width;
            min = Math.max(MIN, Math.min(1f, SHARP * mc.getWindow().getScreenWidth() / base));
            ClientSettings c = ClientSettings.get();
            auto = k.equals(c.shaderWidthFor) && c.shaderWidth > 0 ? size(c.shaderWidth / (float) base) : 1f;
            failed = 2f;
            SunClient.LOG.info("Shader resolution: starts at {}% of {} pixels", Math.round(auto * 100), base);
            quiet(ms, 5000);
        }
        if (mc.level != world) {
            world = mc.level;
            raise(ms);
            quiet(ms, 20_000);            // chunks, players and their skins are still arriving
        } else if (screen && !screenWas) raise(ms);
        screenWas = screen;
        float s = auto;
        // a menu, a window in the background or a frame after a pause says nothing about the GPU
        if (screen || t > 250 || !(mc.isWindowActive() || Boolean.getBoolean("sun.hidden"))) { restart(ms); return s; }
        if (ms < quietUntil) { n = 0; windowStart = ms; return s; }
        if (n < TIMES.length) TIMES[n++] = t;
        if (ms - windowStart < 1000 || n < 8) return s;
        // the slow frames decide (one in twenty is slower), so the FPS asked for is a minimum and not an average;
        // the few beyond that are chunks loading or saving, not the shaders
        Arrays.sort(TIMES, 0, n);
        second(TIMES[(int) (n * 0.95)], ms);
        n = 0;
        windowStart = ms;
        return auto;
    }

    /** The slowest frame time that still holds the chosen FPS; a frame limit below that can't be beaten by drawing less. */
    private static double goal() { return 1000 / Math.min(Modules.FPS_BOOST.shaderFps.get(), limit() * 0.88); }

    private static double limit() {
        Minecraft mc = Minecraft.getInstance();
        double limit = mc.options.framerateLimit().get() >= 260 ? 1000 : mc.options.framerateLimit().get();
        return mc.options.enableVsync().get() ? Math.min(limit, 60) : limit;
    }

    private static void second(double frame, long ms) {
        double goal = goal();
        if (frame > goal * 1.05) {
            easySeconds = 0;
            slowest = slowSeconds++ == 0 ? frame : Math.min(slowest, frame);
            // a few slow seconds can be chunks arriving: four in a row are the shaders
            if (slowSeconds < 4 || auto <= min + 0.01f) return;
            float s = auto;
            while (s > min + 0.01f && predict(slowest, s) > goal * 0.88) s -= STEP;
            failed = auto;
            set(s, slowest, ms);
        } else {
            slowSeconds = 0;
            easiest = easySeconds++ == 0 ? frame : Math.max(easiest, frame);
        }
    }

    /** A bigger size, if there was room for it for half a minute: on entering a world or opening a menu. */
    private static void raise(long ms) {
        if (easySeconds < 30 || auto >= 0.99f) return;
        double goal = goal();
        // at the frame limit the time says nothing about the room left: a small step
        boolean limited = 1000 / easiest > limit() * 0.88;
        float s = auto;
        if (limited) s = auto + 2 * STEP;
        else while (s < 0.99f && predict(easiest, s + STEP) < goal * 0.88) s += STEP;
        s = size(Math.min(s, failed - STEP));
        easySeconds = 0;
        if (s > auto + 0.01f) set(s, easiest, ms);
    }

    private static double predict(double frame, float s) { return frame * (1 - PIXELS + PIXELS * (s * s) / (auto * auto)); }

    private static float size(float s) { return Math.round(Math.max(min, Math.min(1f, s)) / STEP) * STEP; }

    private static void set(float s, double frame, long ms) {
        float to = size(s);
        SunClient.LOG.info("Shader resolution: {}% -> {}% (slow frames: {} ms)", Math.round(auto * 100), Math.round(to * 100), Math.round(frame * 10) / 10.0);
        auto = to;
        ClientSettings c = ClientSettings.get();
        c.shaderWidth = to >= 0.99f ? 0 : Math.round(to * base);
        c.shaderWidthFor = key;
        c.persist();
        quiet(ms, 5000);
    }

    /** Leaves the next moments out: a change, a new world and a new pack are slow at first. */
    private static void quiet(long ms, long millis) { restart(ms); easySeconds = 0; quietUntil = Math.max(quietUntil, ms + millis); }

    private static void restart(long ms) { n = 0; slowSeconds = 0; windowStart = ms; }

    private static String pack() {
        try { return packName == null ? "" : String.valueOf(packName.invoke(null)); } catch (ReflectiveOperationException e) { return ""; }
    }

    /** A shader pack is drawing the world right now. */
    public static boolean shaders() { return shaders(System.currentTimeMillis()); }

    /** Iris by name: it is another mod and may not be there. */
    private static boolean shaders(long ms) {
        if (!looked) {
            looked = true;
            try {
                Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                irisApi = api.getMethod("getInstance").invoke(null);
                packOn = api.getMethod("isShaderPackInUse");
                try { packName = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName"); } catch (ReflectiveOperationException e) { packName = null; }
            } catch (ReflectiveOperationException e) { packOn = null; }
        }
        if (packOn == null) return false;
        if (ms - shadersAt > 250) {
            shadersAt = ms;
            try { shaders = (Boolean) packOn.invoke(irisApi); } catch (ReflectiveOperationException e) { shaders = false; }
        }
        return shaders;
    }
}
