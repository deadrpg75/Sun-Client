package com.vortexclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

/** The Right Shift menu's tabs. Each tab is its own panel screen with the same parent, so Esc / ✕ go back there. */
public final class SolarMenu {
    private SolarMenu() {}

    public static final String[] TABS = {"Mods", "Settings", "Cosmetics", "Waypoints"};

    public static String icon(String tab) {
        if (tab.equals("Settings")) return "settings";
        if (tab.equals("Cosmetics")) return "cosmetics";
        if (tab.equals("Waypoints")) return "waypoints";
        return "mods";
    }

    public static GuiScreen screen(String tab, GuiScreen root) {
        if (tab.equals("Settings")) return new VortexSettingsScreen(root, true);
        if (tab.equals("Cosmetics")) return new CosmeticsScreen(root);
        if (tab.equals("Waypoints")) return new WaypointsScreen(root);
        return new ModMenuScreen(root);
    }

    public static void open(String tab, GuiScreen root) { Minecraft.getMinecraft().displayGuiScreen(screen(tab, root)); }
}
