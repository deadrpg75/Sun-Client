package com.sunclient.hooks;

import com.mojang.blaze3d.platform.Monitor;
import net.minecraft.client.Minecraft;

/**
 * V-Sync off on macOS: a Vulkan frame waits until the screen hands back a picture, and it only does that twice per
 * refresh, so a 60 Hz screen held the game at exactly 120 FPS. Frames the screen has no picture for are drawn and
 * replaced by the next one instead of waiting, as OpenGL does it.
 */
public final class FreeFrames {
    private static final boolean MAC = System.getProperty("os.name", "").startsWith("Mac");
    /** Off = wait for the screen every frame (to compare). */
    public static boolean on = true;
    private static long next, askedAt;
    private static double hz = 60;

    private FreeFrames() {}

    /** Should this frame go to the screen? */
    public static boolean due() {
        Minecraft mc = Minecraft.getInstance();
        if (!MAC || !on || mc.level == null || mc.options.enableVsync().get()) return true;
        long now = System.nanoTime();
        if (now < next) return false;
        if (now - askedAt > 2_000_000_000L) {              // the window can move to another screen
            askedAt = now;
            Monitor m = mc.getWindow().findBestMonitor();
            float rate = m == null || m.currentMode() == null ? 0 : m.currentMode().getRefreshRate();
            hz = rate >= 30 ? rate : 60;
        }
        long gap = (long) (1e9 / (hz * 1.8));              // a little less than the two pictures per refresh
        next = Math.max(next + gap, now);                  // keeps the pace, and never catches up in a burst
        return true;
    }
}
