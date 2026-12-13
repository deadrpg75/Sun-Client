package com.sunclient.fabric;

import com.sunclient.util.MacFullscreen;

import java.lang.reflect.Field;

/**
 * OptiFine on Legacy Fabric (OptiFabric) on macOS. OptiFine's Config.checkDisplayMode re-applies the window once after
 * start and after each fullscreen switch (Display.setResizable / setFullscreen), which macOS aborts because it runs
 * off the main thread. On Forge the optional mixin MixinOptiFineConfig redirects those calls, but OptiFabric defines
 * Config itself, past Mixin. So here OptiFine's two "already checked" flags are kept set: checkDisplayMode then
 * leaves the window alone, and fullscreen goes through Sun Client's own native fullscreen as on Forge.
 */
public final class OptiFineGuard {
    private static boolean looked;
    private static Field desktop, fullscreen;

    private OptiFineGuard() {}

    public static void guard() {
        if (!MacFullscreen.isMac()) return;
        if (!looked) {
            looked = true;
            try {
                Class<?> c = Class.forName("Config", false, OptiFineGuard.class.getClassLoader());
                desktop = c.getDeclaredField("desktopModeChecked");
                fullscreen = c.getDeclaredField("fullscreenModeChecked");
                desktop.setAccessible(true);
                fullscreen.setAccessible(true);
            } catch (Throwable t) {                       // no OptiFine, or another version without these flags
                desktop = fullscreen = null;
            }
        }
        if (desktop == null) return;
        try {
            desktop.setBoolean(null, true);
            fullscreen.setBoolean(null, true);
        } catch (Throwable ignored) {}
    }
}
