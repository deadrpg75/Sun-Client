package com.sunclient.hooks;

import com.mojang.blaze3d.platform.Monitor;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL32C;

/**
 * V-Sync off on macOS: handing a frame to the screen copies the whole picture (5 million pixels with Retina), also when
 * the screen never shows it. Frames the screen has no time for are drawn and replaced by the next one without the copy.
 */
public final class FreeFrames {
    private static final boolean MAC = System.getProperty("os.name", "").startsWith("Mac") && !RetinaSwitch.VULKAN;
    /** Off = every frame goes to the screen (to compare). */
    public static boolean on = true;
    private static boolean skipped;
    private static long next, askedAt;
    private static double hz = 60;
    private static final long[] FENCES = new long[2];
    private static int at;

    private FreeFrames() {}

    /** Should this frame go to the screen? */
    public static boolean due() {
        skipped = false;
        Minecraft mc = Minecraft.getInstance();
        if (!MAC || !on || mc.level == null || mc.options.enableVsync().get()) return true;
        long now = System.nanoTime();
        if (now < next) { skipped = true; return false; }
        if (now - askedAt > 2_000_000_000L) {              // the window can move to another screen
            askedAt = now;
            Monitor m = mc.getWindow().findBestMonitor();
            int rate = m == null || m.getCurrentMode() == null ? 0 : m.getCurrentMode().getRefreshRate();
            hz = rate >= 30 ? rate : 60;
        }
        long gap = (long) (1e9 / (hz * 1.8));
        next = Math.max(next + gap, now);                  // keeps the pace, and never catches up in a burst
        return true;
    }

    /** Instead of the swap: true = this frame stays off the screen. At most two frames wait for the GPU, as with a swap. */
    public static boolean instead() {
        if (!skipped) return false;
        skipped = false;
        at ^= 1;
        long old = FENCES[at];
        if (old != 0) {
            GL32C.glClientWaitSync(old, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, 50_000_000L);
            GL32C.glDeleteSync(old);
        }
        FENCES[at] = GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        GL32C.glFlush();
        return true;
    }
}
