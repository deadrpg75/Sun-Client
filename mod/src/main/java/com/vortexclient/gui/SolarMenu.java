package com.vortexclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;

/** The Right Shift menu's tabs. Each tab is its own panel screen with the same parent, so Esc / ✕ go back there. */
public final class SolarMenu {
    private SolarMenu() {}

    public static final String[] TABS = {"Mods", "Appearance", "Settings", "Cosmetics", "Waypoints", "Minigames"};

    public static String icon(String tab) {
        if (tab.equals("Settings")) return "settings";
        if (tab.equals("Cosmetics")) return "cosmetics";
        if (tab.equals("Waypoints")) return "waypoints";
        if (tab.equals("Minigames")) return "solar";
        return "mods";
    }

    public static GuiScreen screen(String tab, GuiScreen root) {
        if (tab.equals("Appearance")) return new ModMenuScreen(root).show(1);
        if (tab.equals("Settings")) return new VortexSettingsScreen(root, true);
        if (tab.equals("Cosmetics")) return new CosmeticsScreen(root);
        if (tab.equals("Waypoints")) return new WaypointsScreen(root);
        if (tab.equals("Minigames")) return new com.vortexclient.minigame.MinigamesScreen(root);
        return new ModMenuScreen(root);
    }

    /**
     * What the Right Shift key opens: the logo screen over the HUD editor (drag HUD elements right there; its Solar
     * Mods button opens the tabbed menu). The sunrise intro plays only the first time in a game session.
     */
    public static GuiScreen start() { return new HudEditorScreen(null); }

    /** The logo screen's Solar Mods button: the page you left last time ("Reopen last page"), else Mods. */
    public static GuiScreen resume(GuiScreen root) {
        com.vortexclient.config.ClientSettings s = com.vortexclient.config.ClientSettings.get();
        if (s.reopenMenu) for (String t : TABS) if (t.equals(s.lastMenu)) return screen(t, root);
        return new ModMenuScreen(root);
    }

    public static void open(String tab, GuiScreen root) { Minecraft.getMinecraft().displayGuiScreen(screen(tab, root)); }
}
