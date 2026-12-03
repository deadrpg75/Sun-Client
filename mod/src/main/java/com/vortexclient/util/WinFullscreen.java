package com.vortexclient.util;

import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;

/**
 * Windows: borderless fullscreen. LWJGL 2's fullscreen changes the display mode (exclusive fullscreen), which makes
 * Alt-Tab slow, flickers the screen and minimises the game when another window takes focus. Borderless instead
 * recreates the window undecorated at the desktop's size: instant Alt-Tab, works with a second monitor.
 */
public final class WinFullscreen {
    private static boolean on;
    private static Boolean pending;
    private static int frames, px, py, pw, ph;

    private WinFullscreen() {}

    /** Borderless is in charge (Windows and the setting on, or already borderless). */
    public static boolean active() {
        return OS.isWindows() && (on || ClientSettings.get().borderless);
    }

    public static boolean isOn() { return on || Boolean.TRUE.equals(pending); }

    /** Enters / leaves borderless fullscreen (deferred until the window has drawn a couple of frames). */
    public static void set(boolean fullscreen) {
        if (!Display.isCreated() || frames < 3) { pending = fullscreen; return; }
        pending = null;
        apply(fullscreen);
    }

    /** Called at the start of every frame. */
    public static void frameStart() {
        if (frames < 1000) frames++;
        if (pending != null && frames >= 3 && Display.isCreated()) {
            boolean p = pending;
            pending = null;
            apply(p);
        }
    }

    private static void apply(boolean fullscreen) {
        if (fullscreen == on) return;
        try {
            if (fullscreen) {
                if (Display.isFullscreen()) Display.setFullscreen(false);      // leave exclusive mode first
                px = Display.getX();
                py = Display.getY();
                pw = Display.getWidth();
                ph = Display.getHeight();
                DisplayMode desk = Display.getDesktopDisplayMode();
                System.setProperty("org.lwjgl.opengl.Window.undecorated", "true");
                Display.setResizable(false);
                Display.setLocation(0, 0);
                Display.setDisplayMode(new DisplayMode(desk.getWidth(), desk.getHeight()));   // recreates the window
            } else {
                System.setProperty("org.lwjgl.opengl.Window.undecorated", "false");
                Display.setLocation(px, py);
                Display.setDisplayMode(new DisplayMode(Math.max(320, pw), Math.max(240, ph)));
                Display.setResizable(true);
            }
            on = fullscreen;
        } catch (Throwable t) {
            VortexClient.LOG.warn("Borderless fullscreen failed: {}", t.toString());
        }
    }
}
