package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;

/**
 * Solar Core: engine-level work savers for Legacy Fabric. Nothing here changes what you see or what the server
 * gets; each switch only removes repeated work (rebuilding the same text, the same texture names, the same lookups)
 * or moves log writing off the game thread. The hooks live in mod-fabric (com.sunclient.fabric.mixin.perf) and read
 * the flags below, so on Forge this module is not registered at all.
 *
 * Every switch is measured with the in-run A/B bench: -Dsun.bench.ab=solar_core.name_tag_cache (and so on).
 * A chunk lookup cache and a per-tick entity light cache were tried and dropped (no gain, the first was slower).
 */
public class SolarCore extends Module {
    public static SolarCore INSTANCE;

    public final BoolSetting nameTags = add(new BoolSetting("Name tag cache", true));
    public final BoolSetting armour = add(new BoolSetting("Armour texture cache", true));
    public final BoolSetting fontCodes = add(new BoolSetting("Colour code lookups", true));
    public final BoolSetting chunkList = add(new BoolSetting("Lighter chunk list", true));
    public final BoolSetting logging = add(new BoolSetting("Background logging", true));
    public final BoolSetting worldGc = add(new BoolSetting("No pause on world change", true));

    public SolarCore() {
        super("Solar Core", "Faster frames, lighter memory use", Category.PERFORMANCE, true);
        INSTANCE = this;
    }

    private static boolean on(BoolSetting s) { SolarCore c = INSTANCE; return c != null && c.isEnabled() && s.on(); }

    public static boolean nameTags() { return INSTANCE != null && on(INSTANCE.nameTags); }
    public static boolean armour() { return INSTANCE != null && on(INSTANCE.armour); }
    public static boolean fontCodes() { return INSTANCE != null && on(INSTANCE.fontCodes); }
    public static boolean chunkList() { return INSTANCE != null && on(INSTANCE.chunkList); }
    public static boolean worldGc() { return INSTANCE != null && on(INSTANCE.worldGc); }

    /** Async log writing is switched where it can't be reached by a mixin, so the module tells the loader side. */
    public static volatile Runnable loggingChanged;

    public static boolean logging() { return INSTANCE != null && on(INSTANCE.logging); }

    @Override protected void onEnable() { fire(); }
    @Override protected void onDisable() { fire(); }
    @Override public void onTick() {
        boolean now = logging();
        if (now != lastLogging) fire();
    }
    private boolean lastLogging;
    private void fire() { lastLogging = logging(); Runnable r = loggingChanged; if (r != null) r.run(); }
}
