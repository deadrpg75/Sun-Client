package com.sunclient.hooks;

import net.minecraft.client.Minecraft;

/**
 * Retina modes on 26.x. The window comes from SDL3 here (not GLFW), so 1.21.11's surface switch doesn't apply;
 * until the SDL version is written the game keeps Minecraft's own resolution and these are no-ops.
 */
public final class RetinaSwitch {
    private RetinaSwitch() {}

    public static boolean mac() { return System.getProperty("os.name", "").startsWith("Mac"); }

    public static boolean oneX() { return false; }

    public static void tick(Minecraft mc) {}
}
