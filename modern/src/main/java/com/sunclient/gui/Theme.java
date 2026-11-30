package com.sunclient.gui;

import com.sunclient.config.ClientSettings;

/**
 * The two Sun Client looks, same as the launcher: Sunrise (light, warm paper and ink) and Sunset (deep dusk blue
 * with coral). "Auto" follows macOS dark mode, checked in the background every few seconds.
 */
public final class Theme {
    private Theme() {}

    public static boolean light = false;
    public static String name = "Sunset";

    public static int BG, SURFACE, SURFACE_2, SURFACE_SOLID, BORDER, BORDER_STRONG, TEXT, TEXT_2, MUTED, FAINT,
            ACCENT, ACCENT_TEXT, GOLD, RED, GREEN, PRIMARY_BG, PRIMARY_FG, SKY_TOP, SKY_LOW, SCRIM;

    private static volatile boolean macDark = true;
    private static long lastPoll;

    static { apply("Sunset"); }

    public static void apply(String n) {
        if ("Sunrise".equals(n)) {
            name = "Sunrise"; light = true;
            BG = 0xFFF6F1EC; SURFACE = 0xD9FFFFFF; SURFACE_2 = 0xF0FFFFFF; SURFACE_SOLID = 0xFFFBF8F4;
            BORDER = 0x1A18212E; BORDER_STRONG = 0x3C18212E;
            TEXT = 0xFF18212E; TEXT_2 = 0xFF3A4656; MUTED = 0xFF66758A; FAINT = 0xFF9AA4B2;
            ACCENT = 0xFFF08A24; ACCENT_TEXT = 0xFFC2620C; GOLD = 0xFFE8A33D; RED = 0xFFE5484D; GREEN = 0xFF2FB26A;
            PRIMARY_BG = 0xFF18212E; PRIMARY_FG = 0xFFFFFFFF;
            SKY_TOP = 0xFFE9F2FF; SKY_LOW = 0xFFFFE2C8; SCRIM = 0x66F6F1EC;
        } else {
            name = "Sunset"; light = false;
            BG = 0xFF0C1630; SURFACE = 0xC80E1632; SURFACE_2 = 0xE0202A54; SURFACE_SOLID = 0xFF141D3D;
            BORDER = 0x1AF1ECF6; BORDER_STRONG = 0x38F1ECF6;
            TEXT = 0xFFF1ECF6; TEXT_2 = 0xFFCFC8DC; MUTED = 0xFF9AA0C2; FAINT = 0xFF6C7198;
            ACCENT = 0xFFFF9E6B; ACCENT_TEXT = 0xFFFFB48A; GOLD = 0xFFFFC58A; RED = 0xFFFF7A7A; GREEN = 0xFF5AD58F;
            PRIMARY_BG = 0xFFF1ECF6; PRIMARY_FG = 0xFF0C1630;
            SKY_TOP = 0xFF0C1630; SKY_LOW = 0xFFE07558; SCRIM = 0x880C1630;
        }
    }

    /** Re-applies the theme setting ("Auto" asks macOS). Cheap: the macOS check runs on a worker thread. */
    public static void refresh() {
        String want = ClientSettings.get().theme;
        if ("Auto".equals(want)) {
            long now = System.currentTimeMillis();
            if (now - lastPoll > 3000) {
                lastPoll = now;
                Thread t = new Thread(Theme::pollMac, "Sun Client theme");
                t.setDaemon(true);
                t.start();
            }
            want = macDark ? "Sunset" : "Sunrise";
        }
        if (!want.equals(name)) apply(want);
    }

    private static void pollMac() {
        if (!System.getProperty("os.name", "").startsWith("Mac")) return;
        try {
            Process p = new ProcessBuilder("/usr/bin/defaults", "read", "-g", "AppleInterfaceStyle").redirectErrorStream(true).start();
            byte[] b = p.getInputStream().readAllBytes();
            p.waitFor();
            macDark = new String(b).trim().equalsIgnoreCase("Dark");
        } catch (Exception ignored) {}
    }
}
