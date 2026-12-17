package com.sunclient.module;

import com.sunclient.config.ClientSettings;
import com.sunclient.event.EventBus;
import com.sunclient.event.SubscribeEvent;
import com.sunclient.event.TickEvent;

/**
 * Which profile you're on, and what happens when you change something.
 * <ul>
 *   <li>The built-in presets (Max FPS, Balanced, Max quality) are read and use only: the first change made while one is
 *       active copies it into "New Profile 1" (2, 3…), which becomes your current profile.</li>
 *   <li>While one of your own profiles is active, every change is saved into it (a second after the last change).</li>
 * </ul>
 * Settings and mod switches report changes here; loading the config or applying a preset doesn't count.
 */
public final class ProfileTracker {
    private ProfileTracker() {}

    private static int quiet;
    private static long saveAt;
    private static boolean registered;

    /** Changes made between begin and end (loading, applying a preset) aren't edits. */
    public static void begin() { quiet++; }
    public static void end() { quiet = Math.max(0, quiet - 1); }

    /** The current profile: one of yours, or "" while a built-in preset (or nothing) is active. */
    public static String current() { return ClientSettings.get().profile; }

    public static boolean builtIn(String name) {
        for (String p : Presets.ALL) if (p.equals(name)) return true;
        return false;
    }

    /** A setting or mod switch changed. */
    public static void changed() {
        if (quiet > 0 || !ready()) return;
        // only your own edits: a Sun Client menu (mods, options, HUD editor) is open; code that tunes settings
        // in the background must not fork a profile
        if (!(net.minecraft.client.Minecraft.getMinecraft().currentScreen instanceof com.sunclient.gui.SunScreen)) return;
        ClientSettings cs = ClientSettings.get();
        if (cs.profile.isEmpty()) {
            if (!builtIn(cs.preset)) return;                       // no profile yet: plain edits, nothing to fork
            cs.profile = freeName();
            cs.save();
        }
        saveAt = System.currentTimeMillis() + 1000;
        register();
    }

    /** You picked a built-in preset (profile = "") or one of your own. */
    public static void select(String profile) {
        ClientSettings cs = ClientSettings.get();
        cs.profile = profile == null ? "" : profile;
        cs.save();
        saveAt = 0;
    }

    /** "New Profile 1", or the next number that isn't taken. */
    static String freeName() {
        java.util.List<String> taken = PresetFiles.list();
        for (int i = 1; ; i++) {
            String n = "New Profile " + i;
            boolean used = false;
            for (String t : taken) if (t.equalsIgnoreCase(n)) { used = true; break; }
            if (!used) return n;
        }
    }

    private static boolean ready() {
        try { return com.sunclient.SunClient.modules != null && net.minecraft.client.Minecraft.getMinecraft().mcDataDir != null; }
        catch (Throwable t) { return false; }
    }

    private static void register() {
        if (registered) return;
        registered = true;
        EventBus.register(new ProfileTracker.Saver());
    }

    public static final class Saver {
        @SubscribeEvent
        public void onTick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END || saveAt == 0 || System.currentTimeMillis() < saveAt) return;
            saveAt = 0;
            String p = current();
            if (p.isEmpty()) return;
            try { PresetFiles.save(p); } catch (Exception ex) { System.err.println("[Sun Client] Couldn't save profile " + p + ": " + ex); }
        }
    }
}
