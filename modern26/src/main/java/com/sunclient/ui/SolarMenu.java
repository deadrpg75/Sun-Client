package com.sunclient.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The Right Shift menu's tabs. Each tab is its own panel screen with the same parent, so Esc / ✕ go back there. */
public final class SolarMenu {
    private SolarMenu() {}

    public static final String[] TABS = {"Mods", "Browse", "Appearance", "Settings", "Cosmetics", "Waypoints", "Minigames"};

    public static String icon(String tab) {
        switch (tab) {
            case "Settings": return "settings";
            case "Cosmetics": return "cosmetics";
            case "Waypoints": return "waypoints";
            case "Minigames": return "solar";
            default: return "mods";
        }
    }

    public static Screen screen(String tab, Screen root) {
        switch (tab) {
            case "Appearance": return new ModMenuScreen(root).show(1);
            case "Browse": return new BrowseScreen(root);
            case "Settings": return new SunSettingsScreen(root, true);
            case "Cosmetics": return new CosmeticsScreen(root);
            case "Waypoints": return new WaypointsScreen(root);
            case "Minigames": return new MinigamesScreen(root);
            default: return new ModMenuScreen(root);
        }
    }

    /**
     * What the Right Shift key opens: the logo screen over the HUD editor (drag HUD elements right there; its Solar
     * Mods button opens the tabbed menu). The sunrise intro plays only the first time in a game session.
     */
    public static Screen start() { return new HudEditorScreen(null); }

    /** The logo screen's Solar Mods button: the page you left last time ("Reopen last page"), else Mods. */
    public static Screen resume(Screen root) {
        com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
        if (s.reopenMenu) for (String t : TABS) if (t.equals(s.lastMenu)) return screen(t, root);
        return new ModMenuScreen(root);
    }

    public static void open(String tab, Screen root) { Minecraft.getInstance().gui.setScreen(screen(tab, root)); }
}
