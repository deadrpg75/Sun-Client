package com.sunclient.module;

import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;
import com.sunclient.module.setting.Setting;

import java.util.HashMap;
import java.util.Map;

/**
 * How each mod and setting affects FPS and picture quality, shown as green / yellow / red in Sun Mods and
 * Sun Settings. The mod menu's corner switch picks the view: "Max FPS" (green = more FPS) or "Max quality"
 * (green = best picture). Ratings come from the 2026-11-25 benchmarks on an M4 (Skybeat was the one mod
 * with a big cost: ~20% looking forward, ~25% at the sky); HUD modules are nearly free because the HUD is cached.
 */
public final class Impact {
    public enum Level { GOOD, MID, BAD }

    public static final int GREEN = 0xFF4ADE80, YELLOW = 0xFFF5C451, RED = 0xFFEF5D5D;

    public static int color(Level l) { return l == Level.GOOD ? GREEN : l == Level.MID ? YELLOW : RED; }

    /** Short label for a module card, in the chosen view. */
    public static String label(Level l, boolean quality) {
        if (quality) return l == Level.GOOD ? "Best quality" : l == Level.MID ? "Some quality loss" : "Lowers quality";
        return l == Level.GOOD ? "No FPS cost" : l == Level.MID ? "Small FPS cost" : "Costs FPS";
    }

    private static final Map<String, Level[]> MODULES = new HashMap<String, Level[]>();   // id -> {fps, quality}
    static {
        mod("fps_boost", Level.GOOD, Level.MID);          // culls far entities / tile entities
        mod("solar_core", Level.GOOD, Level.GOOD);        // removes repeated work; looks the same
        mod("skybeat", Level.BAD, Level.GOOD);
        mod("fullbright", Level.GOOD, Level.MID);          // flattens lighting
        mod("low_fire", Level.GOOD, Level.MID);
        mod("clear_weather", Level.GOOD, Level.MID);
        mod("vortex_font", Level.GOOD, Level.GOOD);
        mod("music", Level.GOOD, Level.GOOD);
        mod("rewind", Level.GOOD, Level.GOOD);           // a few KB of positions per tick
        mod("recorder", Level.MID, Level.GOOD);         // Afterglow reads frames back (60 a second while on)
        mod("hitboxes", Level.GOOD, Level.GOOD);
        mod("item_physics", Level.GOOD, Level.GOOD);
        mod("hit_color", Level.GOOD, Level.GOOD);
        mod("target_crosshair", Level.GOOD, Level.GOOD);
        mod("hotbar_sorter", Level.GOOD, Level.GOOD);
        mod("skin_layers_3d", Level.MID, Level.GOOD);   // a few hundred small faces per nearby player
    }

    private static void mod(String id, Level fps, Level quality) { MODULES.put(id, new Level[]{fps, quality}); }

    /** Effect of having the module on. Anything not listed (HUDs, crosshair, zoom...) costs nothing either way. */
    public static Level module(Module m, boolean quality) {
        Level[] l = MODULES.get(m.getId());
        return l == null ? Level.GOOD : l[quality ? 1 : 0];
    }

    /** Sort key: best first in the chosen view. */
    public static int rank(Module m, boolean quality) { return module(m, quality).ordinal(); }

    /** Effect of a setting at its current value. */
    public static Level setting(Module m, Setting<?> s, boolean quality) {
        String key = m.getId() + "." + s.getId();
        if (s instanceof BoolSetting) {
            boolean on = ((BoolSetting) s).on();
            if (key.equals("fps_boost.hud_caching")) return quality ? Level.GOOD : on ? Level.GOOD : Level.MID;
            if (key.equals("fps_boost.skip_gl_error_checks")) return on ? Level.GOOD : (quality ? Level.GOOD : Level.MID);
            if (key.equals("fps_boost.apply_to_players")) return quality ? (on ? Level.MID : Level.GOOD) : (on ? Level.GOOD : Level.GOOD);
            if (key.equals("skybeat.sky_player")) return quality ? (on ? Level.GOOD : Level.MID) : (on ? Level.MID : Level.GOOD);
            if (key.equals("skybeat.sky_motion")) return quality ? (on ? Level.GOOD : Level.MID) : Level.GOOD;
            if (key.equals("skybeat.tint_clouds")) return Level.GOOD;
            return Level.GOOD;
        }
        if (s instanceof NumberSetting) {
            double v = ((NumberSetting) s).get();
            if (key.equals("fps_boost.hud_refresh_rate"))
                return quality ? (v >= 120 ? Level.GOOD : v >= 60 ? Level.MID : Level.BAD) : (v <= 60 ? Level.GOOD : v <= 144 ? Level.MID : Level.BAD);
            if (key.equals("fps_boost.entity_render_distance") || key.equals("fps_boost.chest_sign_skull_distance")) {
                boolean vanilla = v == 0;   // 0 = no culling
                if (quality) return vanilla || v >= 64 ? Level.GOOD : v >= 32 ? Level.MID : Level.BAD;
                return vanilla ? Level.BAD : v <= 48 ? Level.GOOD : Level.MID;
            }
            if (key.equals("fps_boost.fps_when_tabbed_out")) return Level.GOOD;
            if (key.equals("skybeat.sky_tint")) return quality ? (v >= 60 ? Level.GOOD : Level.MID) : Level.GOOD;
            if (key.equals("skybeat.size")) return quality ? Level.GOOD : (v > 120 ? Level.MID : Level.GOOD);
            return Level.GOOD;
        }
        if (s instanceof ModeSetting) return Level.GOOD;
        return Level.GOOD;
    }

    /** Whether a setting is rated at all (action buttons and hidden data aren't). */
    public static boolean rated(Setting<?> s) {
        return s instanceof BoolSetting || s instanceof NumberSetting || s instanceof ModeSetting;
    }

    // ------------------------------------------------------------------ Forge mods (by mod id, lower case)

    private static final Map<String, Level[]> FORGE = new HashMap<String, Level[]>();
    static {
        FORGE.put("optifine", new Level[]{Level.GOOD, Level.GOOD});        // the biggest FPS gain; also adds quality options
        FORGE.put("entityculling", new Level[]{Level.GOOD, Level.GOOD});   // skips what you can't see
        FORGE.put("phosphor-lighting", new Level[]{Level.GOOD, Level.GOOD});
        FORGE.put("phosphor", new Level[]{Level.GOOD, Level.GOOD});
        FORGE.put("patcher", new Level[]{Level.MID, Level.GOOD});          // big mod, needs OneConfig; slower than without in our tests
        FORGE.put("ksyxis", new Level[]{Level.GOOD, Level.GOOD});
        FORGE.put("mcmouser", new Level[]{Level.GOOD, Level.GOOD});
        FORGE.put("sun", new Level[]{Level.GOOD, Level.GOOD});
        FORGE.put("sunclient", new Level[]{Level.GOOD, Level.GOOD});
    }

    /** A Forge mod's effect, or null if Sun doesn't know it (Minecraft, Forge and FML are left unrated). */
    public static Level forgeMod(String modId, boolean quality) {
        Level[] l = FORGE.get(modId.toLowerCase());
        return l == null ? null : l[quality ? 1 : 0];
    }

    // ------------------------------------------------------------------ Sun Settings rows

    /** Retina mode: "Off" / "Menus only" / "Full". */
    public static Level retina(String mode, boolean quality) {
        if ("Full".equals(mode)) return quality ? Level.GOOD : Level.BAD;
        if ("Off".equals(mode)) return quality ? Level.BAD : Level.GOOD;
        return quality ? Level.MID : Level.GOOD;   // Menus only: sharp menus, 1x world, same FPS as Off
    }

    private Impact() {}
}
