package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.DisplayMode;

/**
 * Windows: borderless fullscreen. LWJGL 2's fullscreen changes the display mode (exclusive fullscreen), which makes
 * Alt-Tab slow, flickers the screen and minimises the game when another window takes focus. Borderless instead
 * takes the window's frame off and lays it over its monitor: instant Alt-Tab, works with a second monitor. The size is
 * asked from Windows at that moment and checked again every second: LWJGL only knows the desktop size from when the game
 * started, so after a change of resolution or scaling the window used to cover part of the screen.
 */
public final class WinFullscreen {
    private static boolean on;
    private static Boolean pending;
    private static int frames, px, py, pw, ph;
    /** Done by Sun's Windows helper; else by recreating the window. */
    private static boolean helper;
    private static long checked;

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
        long now = System.currentTimeMillis();
        if (on && helper && now - checked > 1000) {
            checked = now;
            WinNative.borderlessKeep();
        }
    }

    private static void apply(boolean fullscreen) {
        if (fullscreen == on) return;
        try {
            if (fullscreen) {
                if (Display.isFullscreen()) Display.setFullscreen(false);      // leave exclusive mode first
                helper = WinNative.ok() && WinNative.borderless(true);
                if (helper) {
                    on = true;
                    SunClient.LOG.info("Borderless fullscreen on");
                    return;
                }
                px = Display.getX();
                py = Display.getY();
                pw = Display.getWidth();
                ph = Display.getHeight();
                DisplayMode desk = Display.getDesktopDisplayMode();
                System.setProperty("org.lwjgl.opengl.Window.undecorated", "true");
                Display.setResizable(false);
                Display.setLocation(0, 0);
                Display.setDisplayMode(new DisplayMode(desk.getWidth(), desk.getHeight()));   // recreates the window
            } else if (helper) {
                WinNative.borderless(false);
            } else {
                System.setProperty("org.lwjgl.opengl.Window.undecorated", "false");
                Display.setLocation(px, py);
                Display.setDisplayMode(new DisplayMode(Math.max(320, pw), Math.max(240, ph)));
                Display.setResizable(true);
            }
            on = fullscreen;
        } catch (Throwable t) {
            SunClient.LOG.warn("Borderless fullscreen failed: {}", t.toString());
        }
    }
}
