package com.sunclient.hooks;

import net.minecraft.client.Minecraft;

/**
 * Retina modes on 26.x. The window comes from SDL3 here (not GLFW), so 1.21.11's surface switch doesn't apply;
 * until the SDL version is written the game keeps Minecraft's own resolution and these are no-ops.
 */
public final class RetinaSwitch {
    private RetinaSwitch() {}

    /** Solar Settings → Retina resolution, the line under the title. */
    public static final String DESCRIPTION = "On 26.3 Off and Menus only both run at 1x for now (max FPS); Full renders at 2x. Applies on restart.";

    public static boolean mac() { return System.getProperty("os.name", "").startsWith("Mac"); }

    public static boolean oneX() { return false; }

    public static void tick(Minecraft mc) {}
}
