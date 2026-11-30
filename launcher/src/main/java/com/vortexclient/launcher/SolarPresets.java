package com.vortexclient.launcher;

import java.awt.Color;
import java.io.*;
import java.nio.charset.Charset;
import java.util.*;

/**
 * Ready-made instances with Solar mods already set up. Each starts from the Max FPS template
 * (OptiFine, Entity Culling, Phosphor, competitive video) and changes Solar modules (config/vortex.json,
 * keyed by module id, settings by lower_snake name), video options and Solar Settings.
 */
final class SolarPresets {
    private SolarPresets() {}

    static final class Preset {
        final String name, tagline, about;
        final Color a, b;                 // card gradient
        final String[] highlights;        // shown as chips
        final Map<String, Map<String, Object>> modules = new LinkedHashMap<String, Map<String, Object>>();
        final Map<String, String> options = new LinkedHashMap<String, String>(), optifine = new LinkedHashMap<String, String>();
        final Map<String, Object> client = new LinkedHashMap<String, Object>();
        int fps;                          // rough FPS rating 1..3 (shown as dots)
        int looks;
        /** 1.21.11 presets: settings for config/sunclient.json, extra mod config files, Iris shaders. */
        boolean modern, shaders;
        final Map<String, Map<String, Object>> files = new LinkedHashMap<String, Map<String, Object>>();

        Preset(String name, String tagline, String about, Color a, Color b, String... highlights) {
            this.name = name; this.tagline = tagline; this.about = about; this.a = a; this.b = b; this.highlights = highlights;
        }

        Preset mod(String id, Object... kv) {
            Map<String, Object> m = modules.get(id);
            if (m == null) modules.put(id, m = new LinkedHashMap<String, Object>());
            for (int i = 0; i + 1 < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
            return this;
        }
        /** Starts from a clean slate: every optional Solar feature off (HUD basics stay as in Max FPS). */
        Preset base() { return off(FEATURES); }
        Preset on(String... ids) { for (String id : ids) mod(id, "enabled", true); return this; }
        Preset off(String... ids) { for (String id : ids) mod(id, "enabled", false); return this; }
        Preset opt(String k, String v) { options.put(k, v); return this; }
        Preset of(String k, String v) { optifine.put(k, v); return this; }
        Preset client(String k, Object v) { client.put(k, v); return this; }
        Preset rating(int fps, int looks) { this.fps = fps; this.looks = looks; return this; }

        /** A 1.21.11 preset: module settings go to config/sunclient.json. */
        Preset modern() { modern = true; return this; }
        Preset shaders() { shaders = true; return this; }
        /** Merges key/values into a JSON mod config (path relative to the instance), "" = the root object. */
        Preset file(String path, Object... kv) {
            Map<String, Object> m = files.get(path);
            if (m == null) files.put(path, m = new LinkedHashMap<String, Object>());
            for (int i = 0; i + 1 < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
            return this;
        }

        /** Writes the preset's changes over the template files in an instance folder. */
        void apply(File dir) {
            if (modern) { applyModern(dir); return; }
            patchJson(new File(dir, "config/vortex.json"), modules);
            Map<String, Map<String, Object>> c = new LinkedHashMap<String, Map<String, Object>>();
            Map<String, Object> cl = new LinkedHashMap<String, Object>(client);
            cl.put("preset", name);
            c.put("", cl);
            patchJson(new File(dir, "config/vortex-client.json"), c);
            patchOptions(new File(dir, "options.txt"), options);
            patchOptions(new File(dir, "optionsof.txt"), optifine);
        }

        private void applyModern(File dir) { applyModernPreset(this, dir); }
    }

    private static void applyModernPreset(Preset p, File dir) {
        Map<String, Map<String, Object>> c = new LinkedHashMap<String, Map<String, Object>>();
        Map<String, Object> modules = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Map<String, Object>> e : p.modules.entrySet()) modules.put(e.getKey(), e.getValue());
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("preset", p.name);
        root.put("pendingPreset", p.name);          // the mod applies its own kit definition (HUD layout) on first start
        c.put("", root);
        Map<String, Object> cl = new LinkedHashMap<String, Object>(p.client);
        if (!cl.isEmpty()) c.put("client", cl);
        patchJson(new File(dir, "config/sunclient.json"), c);
        patchModules(new File(dir, "config/sunclient.json"), modules);
        patchOptions(new File(dir, "options.txt"), p.options);
        for (Map.Entry<String, Map<String, Object>> e : p.files.entrySet()) {
            if (e.getKey().endsWith(".properties")) {
                Map<String, String> kv = new LinkedHashMap<String, String>();
                for (Map.Entry<String, Object> x : e.getValue().entrySet()) kv.put(x.getKey(), String.valueOf(x.getValue()));
                patchProperties(new File(dir, e.getKey()), kv);
            } else {
                Map<String, Map<String, Object>> ch = new LinkedHashMap<String, Map<String, Object>>();
                for (Map.Entry<String, Object> x : e.getValue().entrySet()) {
                    int dot = x.getKey().indexOf('.');
                    String obj = dot < 0 ? "" : x.getKey().substring(0, dot), key = dot < 0 ? x.getKey() : x.getKey().substring(dot + 1);
                    Map<String, Object> m = ch.get(obj);
                    if (m == null) ch.put(obj, m = new LinkedHashMap<String, Object>());
                    m.put(key, x.getValue());
                }
                patchJson(new File(dir, e.getKey()), ch);
            }
        }
    }

    /** config/sunclient.json "modules": each module's object gets the preset's keys merged in. */
    private static void patchModules(File f, Map<String, Object> modules) {
        if (modules.isEmpty()) return;
        try {
            Map<String, Object> root = f.isFile() ? Json.obj(Json.parse(read(f))) : null;
            if (root == null) root = new LinkedHashMap<String, Object>();
            Map<String, Object> all = Json.obj(root.get("modules"));
            if (all == null) root.put("modules", all = new LinkedHashMap<String, Object>());
            for (Map.Entry<String, Object> e : modules.entrySet()) {
                Map<String, Object> m = Json.obj(all.get(e.getKey()));
                if (m == null) all.put(e.getKey(), m = new LinkedHashMap<String, Object>());
                @SuppressWarnings("unchecked") Map<String, Object> kv = (Map<String, Object>) e.getValue();
                m.putAll(kv);
            }
            write(f, Json.write(root));
        } catch (Exception ignored) {}
    }

    /** key=value files (Iris, Lithium). */
    private static void patchProperties(File f, Map<String, String> changes) {
        try {
            List<String> lines = new ArrayList<String>();
            if (f.isFile()) lines.addAll(Arrays.asList(read(f).split("\n")));
            Set<String> done = new HashSet<String>();
            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i);
                int c = l.indexOf('=');
                if (c <= 0 || l.startsWith("#")) continue;
                String k = l.substring(0, c).trim();
                if (changes.containsKey(k)) { lines.set(i, k + "=" + changes.get(k)); done.add(k); }
            }
            for (Map.Entry<String, String> e : changes.entrySet()) if (!done.contains(e.getKey())) lines.add(e.getKey() + "=" + e.getValue());
            StringBuilder sb = new StringBuilder();
            for (String l : lines) if (!l.isEmpty()) sb.append(l).append('\n');
            write(f, sb.toString());
        } catch (IOException ignored) {}
    }

    /** Solar features a preset decides about (the Max FPS template may have any of them on). */
    static final String[] FEATURES = {"hit_color", "target_crosshair", "hitboxes", "item_physics", "hotbar_sorter", "recorder",
            "skybeat", "time_changer", "combo_counter", "reach_display", "no_hurt_cam", "cps", "music", "coordinates"};

    static final List<Preset> ALL = new ArrayList<Preset>();

    static {
        ALL.add(new Preset("Max FPS", "Every frame counts.",
                "The tuned default: OptiFine, Entity Culling, Phosphor and competitive video settings.",
                new Color(0xFFB347), new Color(0xFF6A3D), "1500+ FPS", "FPS + ping", "Keystrokes", "Armour")
                .rating(3, 1));

        ALL.add(new Preset("Bedwars", "Beds and bridges.",
                "Sundial sorts your hotbar the way you like, Halo shows arrows and fireballs, Afterglow keeps the last 30 seconds.",
                new Color(0xFF5E7E), new Color(0xB43CFF), "Sundial", "Halo · projectiles", "Afterglow", "Focal Point")
                .base()
                .on("hotbar_sorter", "target_crosshair", "recorder", "cps", "armor_hud", "potion_effects", "block_outline", "toggle_sprint")
                .mod("hitboxes", "enabled", true, "players", false, "mobs", false, "projectiles", true, "eye_height_line", false, "look_direction", false)
                .mod("recorder", "shadow_rewind_keep_the_last_seconds", true, "rewind_length", 30.0)
                .rating(3, 1));

        ALL.add(new Preset("Duels", "Clean combos.",
                "Sunburn colours every hit, Focal Point lights up when you're on target, keystrokes and CPS show your rhythm.",
                new Color(0xFF453A), new Color(0xFF9F0A), "Sunburn", "Focal Point", "Keystrokes + CPS", "Combo")
                .base()
                .on("hit_color", "target_crosshair", "keystrokes", "cps", "combo_counter", "no_hurt_cam", "toggle_sprint", "armor_hud")
                .mod("hitboxes", "enabled", true, "players", true, "mobs", false, "projectiles", false, "look_direction", false)
                .off("clock", "coordinates", "potion_effects")
                .rating(3, 1));

        ALL.add(new Preset("Cinematic", "Slow down.",
                "Skybeat paints the sky, Golden Hour holds the sunset, Gravity gives items weight, fancy graphics and full Retina.",
                new Color(0x7A5CFF), new Color(0xFF7AB6), "Skybeat", "Golden Hour", "Gravity", "Retina")
                .base()
                .on("skybeat", "time_changer", "item_physics", "recorder")
                .mod("time_changer", "time", "Sunset")
                .off("fps", "ping", "keystrokes", "clock", "armor_hud", "potion_effects")
                .opt("fancyGraphics", "true").opt("renderDistance", "16").opt("ao", "2").opt("clouds", "true").opt("particles", "0")
                .of("ofClouds", "2").of("ofCustomSky", "true").of("ofConnectedTextures", "2").of("ofBetterGrass", "2").of("ofDynamicLights", "2")
                .client("retina", true).client("lowResWorld", false)
                .rating(1, 3));

        ALL.add(new Preset("Clean", "Just the game.",
                "Just an FPS counter and a crisp crosshair. Every other HUD stays out of your way.",
                new Color(0x5AC8FA), new Color(0x34C759), "FPS only", "Crosshair", "No clutter")
                .base()
                .on("fps", "crosshair")
                .off("keystrokes", "ping", "clock", "armor_hud", "potion_effects", "cps", "coordinates", "music", "skybeat")
                .rating(3, 2));
    }

    /** True when the instance came from a preset that runs Iris shaders (gets Iris and a shader pack). */
    static boolean wantsShaders(Instance in) {
        Preset p = byName(in.version, in.preset);
        return p != null && p.shaders;
    }

    static Preset byName(String version, String n) {
        for (Preset p : list(GameVersion.of(version))) if (p.name.equals(n)) return p;
        return null;
    }

    static List<Preset> list(GameVersion v) { return v.modern() ? ModernPresets.ALL : ALL; }

    static Preset byName(String n) {
        for (Preset p : ALL) if (p.name.equals(n)) return p;
        return null;
    }

    // ------------------------------------------------------------------ file patching

    /** Merges values into a JSON object file: key "" means the root object, others a child object. */
    private static void patchJson(File f, Map<String, Map<String, Object>> changes) {
        if (changes.isEmpty()) return;
        try {
            Map<String, Object> root = f.isFile() ? Json.obj(Json.parse(read(f))) : null;
            if (root == null) root = new LinkedHashMap<String, Object>();
            for (Map.Entry<String, Map<String, Object>> e : changes.entrySet()) {
                Map<String, Object> target;
                if (e.getKey().isEmpty()) target = root;
                else {
                    target = Json.obj(root.get(e.getKey()));
                    if (target == null) root.put(e.getKey(), target = new LinkedHashMap<String, Object>());
                }
                target.putAll(e.getValue());
            }
            write(f, Json.write(root));
        } catch (Exception ignored) {}
    }

    /** Sets key:value lines in options.txt-style files (adds missing keys). */
    private static void patchOptions(File f, Map<String, String> changes) {
        if (changes.isEmpty()) return;
        try {
            List<String> lines = new ArrayList<String>();
            if (f.isFile()) lines.addAll(Arrays.asList(read(f).split("\n")));
            Set<String> done = new HashSet<String>();
            for (int i = 0; i < lines.size(); i++) {
                String l = lines.get(i);
                int c = l.indexOf(':');
                if (c <= 0) continue;
                String k = l.substring(0, c);
                if (changes.containsKey(k)) { lines.set(i, k + ":" + changes.get(k)); done.add(k); }
            }
            for (Map.Entry<String, String> e : changes.entrySet()) if (!done.contains(e.getKey())) lines.add(e.getKey() + ":" + e.getValue());
            StringBuilder sb = new StringBuilder();
            for (String l : lines) if (!l.isEmpty()) sb.append(l).append('\n');
            write(f, sb.toString());
        } catch (IOException ignored) {}
    }

    private static String read(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try { return Modrinth.readAll(in); } finally { in.close(); }
    }

    private static void write(File f, String s) throws IOException {
        f.getParentFile().mkdirs();
        Writer w = new OutputStreamWriter(new FileOutputStream(f), Charset.forName("UTF-8"));
        try { w.write(s); } finally { w.close(); }
    }
}
