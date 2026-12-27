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

    // the page that was showing last, kept as it was (scroll, search, open mod) while you stay in the same world
    private static SunScreen last;
    private static java.lang.ref.WeakReference<Object> lastWorld;

    /** Every frame of a menu page: this is the page to come back to. */
    static void showing(SunScreen s, float scroll) {
        last = s;
        Object w = Minecraft.getInstance().level;
        if (lastWorld == null || lastWorld.get() != w) lastWorld = new java.lang.ref.WeakReference<Object>(w);
        com.sunclient.config.ClientSettings c = com.sunclient.config.ClientSettings.get();
        c.lastMenu = s.menuTab();
        c.menuScroll = scroll;
    }

    /** The logo screen is showing: that is where Right Shift comes back to. */
    static void logo() {
        last = null;
        com.sunclient.config.ClientSettings.get().lastMenu = "";
    }

    /**
     * What the Right Shift key opens: the page you left last time, as it was (Solar Settings → Right Shift opens), else
     * the logo screen over the HUD editor (drag HUD elements right there; its Solar Mods button opens the menu).
     */
    public static Screen start() {
        com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
        if (!s.reopenMenu || s.lastMenu == null || s.lastMenu.isEmpty()) return new HudEditorScreen(null);
        if (last != null && last.parent instanceof HudEditorScreen && lastWorld != null && lastWorld.get() == Minecraft.getInstance().level) return last;
        float at = s.menuScroll;                         // another world, or the game was restarted: the same page, made again
        for (String t : TABS) if (t.equals(s.lastMenu)) {
            Screen made = screen(t, new HudEditorScreen(null));
            return made instanceof SunScreen && at > 0 ? ((SunScreen) made).scrollTo(at) : made;
        }
        return new HudEditorScreen(null);
    }

    /** The logo screen's Solar Mods button: the page you left last time ("Reopen last page"), else Mods. */
    public static Screen resume(Screen root) {
        com.sunclient.config.ClientSettings s = com.sunclient.config.ClientSettings.get();
        if (s.reopenMenu) for (String t : TABS) if (t.equals(s.lastMenu)) return screen(t, root);
        return new ModMenuScreen(root);
    }

    public static void open(String tab, Screen root) { Minecraft.getInstance().gui.setScreen(screen(tab, root)); }
}
