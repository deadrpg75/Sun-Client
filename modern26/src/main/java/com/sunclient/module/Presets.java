package com.sunclient.module;

import com.google.gson.JsonObject;
import com.sunclient.config.Config;

import java.util.ArrayList;
import java.util.List;

/**
 * Kits: a ready-made set of Solar mods and a HUD layout for a way of playing. Picking one in game (or a preset
 * instance in the launcher, which sets "pendingPreset") switches every optional mod off, then sets up the kit.
 */
public final class Presets {
    private Presets() {}

    public static final class Kit {
        public final String name, tagline, about;
        public final int a, b;
        public final String[] chips;
        final List<Object[]> steps = new ArrayList<>();
        Kit(String name, String tagline, String about, int a, int b, String... chips) {
            this.name = name; this.tagline = tagline; this.about = about; this.a = a; this.b = b; this.chips = chips;
        }
        /** Puts a HUD element at x / y (fractions of the screen) anchored by ax / ay, plus settings. */
        Kit at(String id, double x, double y, double ax, double ay, double scale, Object... kv) {
            Object[] s = new Object[kv.length + 12];
            int i = 0;
            s[i++] = id; s[i++] = "enabled"; s[i++] = true; s[i++] = "x"; s[i++] = x; s[i++] = "y"; s[i++] = y;
            s[i++] = "ax"; s[i++] = ax; s[i++] = "ay"; s[i++] = ay;
            Object[] full = new Object[kv.length + 13];
            System.arraycopy(s, 0, full, 0, 11);
            full[11] = "scale"; full[12] = scale;
            System.arraycopy(kv, 0, full, 13, kv.length);
            steps.add(full);
            return this;
        }
        Kit on(String id, Object... kv) {
            Object[] full = new Object[kv.length + 3];
            full[0] = id; full[1] = "enabled"; full[2] = true;
            System.arraycopy(kv, 0, full, 3, kv.length);
            steps.add(full);
            return this;
        }
        Kit off(String id) { steps.add(new Object[]{id, "enabled", false}); return this; }

        final List<Object[]> columns = new ArrayList<>();
        /**
         * Stacks HUD elements from a corner, one under (or above) the other with a 2 unit gap, by their real height
         * when the kit is applied: x / y is where the first one goes, ax / ay its anchor.
         */
        Kit column(double x, double y, double ax, double ay, String... ids) {
            columns.add(new Object[]{x, y, ax, ay, ids});
            for (String id : ids) on(id);
            return this;
        }
    }

    public static final List<Kit> ALL = new ArrayList<>();

    /** Mods a kit decides about (everything else keeps the player's choice). */
    private static final String[] OPTIONAL = {"cps", "keystrokes", "combo", "reach", "armor", "potions", "item_counter", "cooldowns",
            "totem_tracker", "coords", "direction", "clock", "speed", "day", "memory", "server", "pack", "session", "sprint_status",
            "low_shield", "low_fire", "small_totem", "hit_color", "particles", "time_changer", "clear_weather", "block_outline",
            "crosshair", "own_nametag", "fps", "ping"};

    // corners and columns: top-left (TL), top-right (TR), middle-right (MR), below the crosshair (CX), middle-left (ML)
    private static final double L = 0.004, R = 0.996, T = 0.006;

    static {
        ALL.add(new Kit("Max FPS", "Every frame counts.", "FPS, ping, keystrokes, armour and potions. Low fire and low shield.",
                0xFFFFB347, 0xFFFF6A3D, "1000+ FPS", "Keystrokes", "Armour")
                .column(L, T, 0, 0, "fps", "ping", "keystrokes")
                .at("armor", R, 0.5, 1, 0.5, 1.0).at("potions", R, T, 1, 0, 1.0)
                .on("low_fire").on("low_shield"));

        ALL.add(new Kit("Sword", "First hit wins.", "Keystrokes with CPS, combo and reach, Sunburn hit colour, crits x2, low shield.",
                0xFFFF453A, 0xFFFF9F0A, "Combo + reach", "Sunburn", "Crits x2")
                .column(L, T, 0, 0, "fps", "ping", "keystrokes")
                .on("keystrokes", "show_cps", true)
                .column(0.5, 0.58, 0.5, 0, "combo", "reach")
                .at("armor", R, 0.5, 1, 0.5, 1.0, "show_percent", true).at("potions", R, T, 1, 0, 1.0)
                .at("item_counter", L, 0.98, 0, 1, 1.0, "items", "totem_of_undying,golden_apple,ender_pearl")
                .on("hit_color").on("particles", "crit_multiplier", 2.0).on("low_shield").on("low_fire").on("crosshair"));

        ALL.add(new Kit("Axe", "Break the shield.", "Shield and item cooldowns in the middle, low shield, totems and gapples, combo.",
                0xFFC8A165, 0xFF8C5A2B, "Shield cooldown", "Low shield", "Totems")
                .column(L, T, 0, 0, "fps", "ping", "keystrokes")
                .on("keystrokes", "show_cps", true)
                .column(0.5, 0.57, 0.5, 0, "cooldowns", "combo")
                .at("armor", R, 0.5, 1, 0.5, 1.0, "show_percent", true).at("potions", R, T, 1, 0, 1.0)
                .at("item_counter", L, 0.98, 0, 1, 1.0, "items", "totem_of_undying,golden_apple,shield")
                .on("low_shield", "height", 0.26).on("hit_color").on("low_fire").on("crosshair"));

        ALL.add(new Kit("Mace", "What goes up…", "Wind charge and pearl cooldowns, fall speed and height, small totem, low fire.",
                0xFF7A8BA8, 0xFF3A4A6B, "Wind charges", "Fall speed", "Small totem")
                .column(L, T, 0, 0, "fps", "ping", "coords")
                .on("coords", "only_height", true)
                .column(0.5, 0.57, 0.5, 0, "cooldowns", "speed")
                .on("speed", "vertical", true)
                .at("item_counter", L, 0.98, 0, 1, 1.0, "items", "wind_charge,ender_pearl,totem_of_undying,golden_apple")
                .at("armor", R, 0.5, 1, 0.5, 1.0, "show_percent", true).at("potions", R, T, 1, 0, 1.0)
                .on("small_totem").on("low_fire").on("low_shield").on("crosshair"));

        ALL.add(new Kit("Crystal", "Pop, pop, pop.", "Crystal, obsidian, anchor and totem counts, a totem pop tracker, small totem.",
                0xFFD96CFF, 0xFF6A3DE8, "Totem tracker", "Crystals", "Small totem")
                .column(L, T, 0, 0, "fps", "ping", "cps")
                .at("item_counter", L, 0.98, 0, 1, 1.0,
                        "items", "end_crystal,obsidian,respawn_anchor,glowstone,totem_of_undying,golden_apple,experience_bottle")
                .column(R, T, 1, 0, "potions", "totem_tracker")
                .at("armor", R, 0.98, 1, 1, 1.0, "show_percent", true)
                .on("small_totem", "size", 0.35).on("low_fire").on("low_shield"));

        ALL.add(new Kit("Pot", "Drink up.", "Big potion timers, splash potion and pearl counts, pearl cooldown, armour.",
                0xFFFF5E7E, 0xFFB43CFF, "Potion timers", "Pot count", "Pearls")
                .column(L, T, 0, 0, "fps", "ping")
                .at("potions", L, 0.5, 0, 0.5, 1.15)
                .at("item_counter", R, 0.98, 1, 1, 1.0, "items", "splash_potion,ender_pearl,golden_apple,totem_of_undying")
                .at("cooldowns", 0.5, 0.6, 0.5, 0, 1.0).at("armor", R, 0.5, 1, 0.5, 1.0, "show_percent", true)
                .on("low_fire").on("hit_color"));

        ALL.add(new Kit("UHC", "Last one standing.", "Gapples, arrows and buckets, coordinates and a compass, combo and reach.",
                0xFFFFD60A, 0xFFFF7A3D, "Gapples", "Compass", "Reach")
                .column(L, T, 0, 0, "coords", "fps", "ping")
                .on("coords", "show_biome", true)
                .at("direction", 0.5, T, 0.5, 0, 1.0)
                .at("item_counter", L, 0.98, 0, 1, 1.0, "items", "golden_apple,arrow,water_bucket,lava_bucket,cobweb")
                .at("armor", R, 0.5, 1, 0.5, 1.0, "show_percent", true).at("potions", R, T, 1, 0, 1.0)
                .column(0.5, 0.58, 0.5, 0, "combo", "reach")
                .on("low_fire").on("low_shield").on("hit_color"));

        ALL.add(new Kit("SMP", "Build, explore, survive.", "Coordinates with biome, compass, clock and day, speed, armour and potions.",
                0xFF34C759, 0xFF1BA48A, "Coordinates", "Compass", "Day + clock")
                .column(L, T, 0, 0, "coords", "speed", "fps", "ping")
                .on("coords", "show_biome", true, "show_direction", true)
                .at("direction", 0.5, T, 0.5, 0, 1.0)
                .column(R, T, 1, 0, "clock", "day", "potions")
                .at("armor", R, 0.98, 1, 1, 1.0));

        ALL.add(new Kit("Shaders", "Golden hour, always.", "Minimal HUD for Iris shaders: FPS only, Golden Hour at sunset.",
                0xFF7A5CFF, 0xFFFF7AB6, "Iris", "Golden Hour", "Minimal")
                .column(L, T, 0, 0, "fps").off("ping").on("time_changer", "time", "Sunset"));

        ALL.add(new Kit("Clean", "Just the game.", "An FPS counter and a crisp crosshair. Nothing else on screen.",
                0xFF5AC8FA, 0xFF34C759, "FPS only", "Crosshair")
                .column(L, T, 0, 0, "fps").off("ping").on("crosshair"));
    }

    // ------------------------------------------------------------------ HUD presets (Solar Mods): HUD elements only

    /** HUD layouts: they only turn HUD elements on, off and into place; every other Solar mod keeps your choice. */
    public static final List<Kit> HUD = new ArrayList<>();

    static {
        HUD.add(new Kit("Minimalist", "Only the essentials.", "FPS in the corner and your armour by the hotbar.", 0xFF8E8E93, 0xFFC7C7CC)
                .column(L, T, 0, 0, "fps").at("armor", R, 0.5, 1, 0.5, 1.0));
        HUD.add(new Kit("PvP", "Every fight.", "FPS, ping, keystrokes with CPS, combo and reach, armour, shield, potions, cooldowns.", 0xFFFF453A, 0xFFFF9F0A)
                .column(L, T, 0, 0, "fps", "ping", "keystrokes").on("keystrokes", "show_cps", true)
                .column(0.5, 0.58, 0.5, 0, "combo", "reach")
                .at("armor", R, 0.5, 1, 0.5, 1.0).at("potions", R, T, 1, 0, 1.0).at("cooldowns", 0.5, 0.7, 0.5, 0, 1.0)
                .on("shield_status"));
        HUD.add(new Kit("Crystal", "Pops and pearls.", "FPS, ping, CPS, totems, item counts, cooldowns and armour.", 0xFFBF5AF2, 0xFFFF7AB6)
                .column(L, T, 0, 0, "fps", "ping", "cps", "totem_tracker", "item_counter")
                .at("armor", R, 0.5, 1, 0.5, 1.0).at("cooldowns", 0.5, 0.7, 0.5, 0, 1.0).at("potions", R, T, 1, 0, 1.0));
        HUD.add(new Kit("SMP", "Build, explore, survive.", "Coordinates, compass, day and clock, speed, potions and armour.", 0xFF34C759, 0xFF5AC8FA)
                .column(L, T, 0, 0, "fps", "coords", "direction", "day", "clock", "speed")
                .at("armor", R, 0.5, 1, 0.5, 1.0).at("potions", R, T, 1, 0, 1.0));
        HUD.add(new Kit("Info", "Everything at a glance.", "FPS, ping, memory, server, session, coordinates, compass and more.", 0xFF5E8FB3, 0xFFFFB347)
                .column(L, T, 0, 0, "fps", "ping", "memory", "server", "session", "pack")
                .column(R, T, 1, 0, "coords", "direction", "speed", "day", "clock")
                .at("armor", R, 0.5, 1, 0.5, 1.0));
        HUD.add(new Kit("None", "A clear screen.", "Every HUD element off.", 0xFF3A3A3C, 0xFF636366));
    }

    /** Applies a HUD preset: all HUD elements off, then the preset's on, in place. */
    public static boolean applyHud(String name) {
        ProfileTracker.begin();
        try { return applyHudQuiet(name); } finally { ProfileTracker.end(); ProfileTracker.select(""); }
    }

    private static boolean applyHudQuiet(String name) {
        Kit k = null;
        for (Kit h : HUD) if (h.name.equalsIgnoreCase(name)) k = h;
        if (k == null) return false;
        for (HudModule h : Modules.huds()) h.setEnabled(false);
        run(k);
        Config.hudPreset = k.name;
        Config.dirty();
        return true;
    }

    public static Kit byName(String n) {
        for (Kit k : ALL) if (k.name.equalsIgnoreCase(n)) return k;
        return null;
    }

    /** Applies a kit. Returns false if there's no kit by that name. */
    public static boolean apply(String name) {
        ProfileTracker.begin();
        try { return applyQuiet(name); } finally { ProfileTracker.end(); }
    }

    private static boolean applyQuiet(String name) {
        Kit k = byName(name);
        if (k == null) return false;
        for (String id : OPTIONAL) {
            Module m = Modules.byId(id);
            if (m != null) m.setEnabled(false);
        }
        run(k);
        if (k.name.equals("Max FPS") && com.sunclient.hooks.RetinaSwitch.mac()) com.sunclient.config.ClientSettings.get().retina = false;
        Config.preset = k.name;
        Config.dirty();
        return true;
    }

    /** Sets up a kit's or HUD preset's mods and places its HUD columns. */
    private static void run(Kit k) {
        // the mods this kit uses start from their defaults, so nothing from the last kit lingers
        java.util.Set<String> reset = new java.util.HashSet<>();
        for (Object[] s : k.steps) {
            Module m = Modules.byId((String) s[0]);
            if (m != null && reset.add(m.id)) m.resetSettings();
        }
        for (Object[] s : k.steps) {
            Module m = Modules.byId((String) s[0]);
            if (m == null) continue;
            JsonObject o = new JsonObject();
            for (int i = 1; i + 1 < s.length; i += 2) {
                Object v = s[i + 1];
                if (v instanceof Boolean) o.addProperty((String) s[i], (Boolean) v);
                else if (v instanceof Number) o.addProperty((String) s[i], (Number) v);
                else o.addProperty((String) s[i], String.valueOf(v));
            }
            m.load(o);
        }
        for (Object[] c : k.columns) {
            double x = (Double) c[0], y = (Double) c[1], ax = (Double) c[2], ay = (Double) c[3];
            int off = 0;
            for (String id : (String[]) c[4]) {
                Module m = Modules.byId(id);
                if (!(m instanceof HudModule)) continue;
                HudModule h = (HudModule) m;
                h.x = x; h.y = y; h.ax = ax; h.ay = ay; h.ox = 0; h.scale.set(1.0);
                int hh = Math.round(h.height() * h.scale.f());
                if (ay > 0.66) { h.oy = -off; } else h.oy = off;
                off += hh + 2;
            }
        }
    }
}
