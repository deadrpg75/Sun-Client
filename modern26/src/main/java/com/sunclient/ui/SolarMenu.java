package com.sunclient.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The Right Shift menu's tabs. Each tab is its own panel screen with the same parent, so Esc / ✕ go back there. */
public final class SolarMenu {
    private SolarMenu() {}

    public static final String[] TABS = {"Mods", "Settings", "Cosmetics", "Waypoints"};

    public static String icon(String tab) {
        switch (tab) {
            case "Settings": return "settings";
            case "Cosmetics": return "cosmetics";
            case "Waypoints": return "waypoints";
            default: return "mods";
        }
    }

    public static Screen screen(String tab, Screen root) {
        switch (tab) {
            case "Settings": return new VortexSettingsScreen(root, true);
            case "Cosmetics": return new CosmeticsScreen(root);
            case "Waypoints": return new WaypointsScreen(root);
            default: return new ModMenuScreen(root);
        }
    }

    public static void open(String tab, Screen root) { Minecraft.getInstance().gui.setScreen(screen(tab, root)); }
}
