package com.sunclient.module;

import com.sunclient.SunClient;
import com.sunclient.config.Config;
import net.minecraft.client.Minecraft;

/**
 * Your current profile. The built-in presets are read and use only: the first change made on top of one goes into
 * "New Profile 1" (2, 3…), which becomes the current profile. While one of your own profiles is current, every
 * change is saved into it a second later. Loading the config or applying a preset doesn't count as a change.
 */
public final class ProfileTracker {
    private ProfileTracker() {}

    private static int quiet;
    private static long saveAt;

    public static void begin() { quiet++; }
    public static void end() { quiet = Math.max(0, quiet - 1); }

    /** One of your profiles, or "" while a built-in preset (or nothing) is in use. */
    public static String current() { return Config.profile; }

    /** A setting, a mod switch or a HUD position changed. */
    public static void changed() {
        if (quiet > 0) return;
        Minecraft mc = Minecraft.getInstance();
        // only your own edits: a Sun Client menu is open
        if (mc == null || !(mc.gui.screen() instanceof com.sunclient.ui.SunScreen)) return;
        if (Config.profile.isEmpty()) {
            java.util.List<String> taken = PresetFiles.list();
            int i = 1;
            while (taken.contains("New Profile " + i)) i++;
            Config.profile = "New Profile " + i;
            Config.hudPreset = "";
        }
        saveAt = System.currentTimeMillis() + 1000;
    }

    /** You picked a built-in preset ("") or one of your own. */
    public static void select(String name) {
        Config.profile = name == null ? "" : name;
        saveAt = 0;
        Config.dirty();
    }

    public static void tick() {
        if (saveAt == 0 || System.currentTimeMillis() < saveAt) return;
        saveAt = 0;
        if (Config.profile.isEmpty() || Boolean.getBoolean("sunclient.autotest")) return;
        try { PresetFiles.save(Config.profile); } catch (Exception e) { SunClient.LOG.warn("Couldn't save profile {}: {}", Config.profile, e.toString()); }
    }
}
