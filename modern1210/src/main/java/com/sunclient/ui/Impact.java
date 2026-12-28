package com.sunclient.ui;

import com.sunclient.module.Module;
import com.sunclient.module.Setting;

import java.util.HashMap;
import java.util.Map;

/**
 * How each mod affects FPS and picture quality, shown as green / yellow / red in Solar Mods (as on 1.8.9).
 * Measured on 1.21.11 with Sodium: HUD elements and nearly every mod are free; a few trade a little FPS or detail.
 */
public final class Impact {
    public enum Level { GOOD, MID, BAD }

    public static final int GREEN = 0xFF4ADE80, YELLOW = 0xFFF5C451, RED = 0xFFEF5D5D;

    public static int color(Level l) { return l == Level.GOOD ? GREEN : l == Level.MID ? YELLOW : RED; }

    public static String label(Level l, boolean quality) {
        if (quality) return l == Level.GOOD ? "Best quality" : l == Level.MID ? "Some quality loss" : "Lowers quality";
        return l == Level.GOOD ? "No FPS cost" : l == Level.MID ? "Small FPS cost" : "Costs FPS";
    }

    private static final Map<String, Level[]> MODULES = new HashMap<>();
    static {
        mod("fps_boost", Level.GOOD, Level.MID);
        mod("fullbright", Level.GOOD, Level.MID);
        mod("low_fire", Level.GOOD, Level.MID);
        mod("clear_weather", Level.GOOD, Level.MID);
        mod("particles", Level.MID, Level.GOOD);
        mod("music", Level.GOOD, Level.GOOD);
        mod("small_totem", Level.GOOD, Level.MID);
    }

    private static void mod(String id, Level fps, Level quality) { MODULES.put(id, new Level[]{fps, quality}); }

    public static Level module(Module m, boolean quality) {
        Level[] l = MODULES.get(m.getId());
        return l == null ? Level.GOOD : l[quality ? 1 : 0];
    }

    public static int rank(Module m, boolean quality) { return module(m, quality).ordinal(); }

    public static boolean rated(Setting<?> s) { return false; }

    public static Level setting(Module m, Setting<?> s, boolean quality) { return Level.GOOD; }

    /** Retina mode: Off costs nothing, Menus only a little (a sharp HUD over a 1x world), Full renders 4x the pixels. */
    public static Level retina(String mode, boolean quality) {
        if ("Full".equals(mode)) return quality ? Level.GOOD : Level.BAD;
        return "Off".equals(mode) && !quality ? Level.GOOD : Level.MID;
    }

    /** Known Fabric mods: performance mods are green, shaders red. */
    public static Level fabricMod(String id, boolean quality) {
        switch (id) {
            case "sodium": case "lithium": case "ferritecore": case "immediatelyfast": case "entityculling": case "moreculling":
            case "dynamic_fps": case "badoptimizations": case "krypton": case "scalablelux": case "sodium-extra": case "threadtweak":
                return quality ? Level.MID : Level.GOOD;
            case "iris": return quality ? Level.GOOD : Level.BAD;
            default: return null;
        }
    }
}
