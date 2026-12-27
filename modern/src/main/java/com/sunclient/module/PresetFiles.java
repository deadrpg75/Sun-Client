package com.sunclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sunclient.config.Config;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Your own presets: every Solar mod's switch, settings and HUD position, saved as a .sunpreset file (JSON) in
 * config/sunclient/presets. Export writes one to Downloads to share; Import reads one (also from 1.8.9 or 26.3:
 * mods are matched by id, then by name).
 */
public final class PresetFiles {
    private PresetFiles() {}

    public static final String EXT = "sunpreset";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static Path dir() { return FabricLoader.getInstance().getConfigDir().resolve("sunclient").resolve("presets"); }

    public static List<String> list() {
        List<String> out = new ArrayList<>();
        File[] fs = dir().toFile().listFiles();
        if (fs != null) for (File f : fs) if (f.getName().endsWith("." + EXT)) out.add(f.getName().substring(0, f.getName().length() - EXT.length() - 1));
        out.sort(String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static JsonObject snapshot(String name) {
        JsonObject root = new JsonObject();
        root.addProperty("sunPreset", 1);
        root.addProperty("name", name);
        root.addProperty("game", FabricLoader.getInstance().getModContainer("minecraft").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
        JsonObject mods = new JsonObject();
        for (Module m : Modules.all()) {
            JsonObject o = m.save();
            o.addProperty("name", m.getName());
            mods.add(m.id, o);
        }
        root.add("modules", mods);
        root.add("client", clientSnapshot());
        return root;
    }

    /** Fields of ClientSettings that belong to the account or this computer, never written to a preset. */
    private static final java.util.Set<String> CLIENT_EXCLUDED = new java.util.HashSet<String>(java.util.Arrays.asList(
            "unlocked", "bestSprint", "welcomed", "lastMenu", "menuQuery", "menuMod", "menuChip", "menuScroll", "preset",
            "retina", "lowResWorld"));

    /** Solar's own settings (theme, look, cosmetics outfit, HUD style choices), minus account and display-specific ones. */
    static JsonObject clientSnapshot() {
        JsonObject all = GSON.toJsonTree(com.sunclient.config.ClientSettings.get()).getAsJsonObject();
        JsonObject out = new JsonObject();
        for (java.util.Map.Entry<String, JsonElement> e : all.entrySet())
            if (!CLIENT_EXCLUDED.contains(e.getKey())) out.add(e.getKey(), e.getValue());
        return out;
    }

    /** Copies the preset's client section into ClientSettings, field by field (unknown or excluded keys are ignored). */
    static void applyClient(JsonObject c) {
        com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get();
        for (java.util.Map.Entry<String, JsonElement> e : c.entrySet()) {
            if (CLIENT_EXCLUDED.contains(e.getKey())) continue;
            try {
                java.lang.reflect.Field f = com.sunclient.config.ClientSettings.class.getDeclaredField(e.getKey());
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || java.lang.reflect.Modifier.isFinal(f.getModifiers())) continue;
                f.setAccessible(true);
                f.set(cs, GSON.fromJson(e.getValue(), f.getGenericType()));
            } catch (Exception ignored) {}
        }
    }

    private static String clean(String name) {
        String n = name.replaceAll("[\\\\/:*?\"<>|]", "").trim();
        return n.isEmpty() ? "Preset" : n.length() > 32 ? n.substring(0, 32) : n;
    }

    /** Saves the current setup under {@code name}. Returns the name used. */
    public static String save(String name) throws Exception {
        String n = clean(name);
        Files.createDirectories(dir());
        Files.writeString(dir().resolve(n + "." + EXT), GSON.toJson(snapshot(n)), StandardCharsets.UTF_8);
        return n;
    }

    /** A name not taken yet: "My preset", "My preset 2", … */
    public static String freeName(String base) {
        List<String> taken = list();
        String n = clean(base);
        for (int i = 2; containsIgnoreCase(taken, n); i++) n = clean(base) + " " + i;
        return n;
    }

    private static boolean containsIgnoreCase(List<String> l, String s) {
        for (String t : l) if (t.equalsIgnoreCase(s)) return true;
        return false;
    }

    public static JsonObject read(File f) throws Exception {
        JsonElement e = JsonParser.parseString(Files.readString(f.toPath(), StandardCharsets.UTF_8));
        if (!e.isJsonObject() || !e.getAsJsonObject().has("modules")) throw new IllegalArgumentException("Not a Sun Client preset");
        return e.getAsJsonObject();
    }

    /** Applies a saved preset by name. Returns how many mods it changed. */
    public static int apply(String name) throws Exception { return apply(read(dir().resolve(clean(name) + "." + EXT).toFile())); }

    public static int apply(JsonObject preset) {
        ProfileTracker.begin();
        try { return applyQuiet(preset); } finally { ProfileTracker.end(); }
    }

    private static int applyQuiet(JsonObject preset) {
        JsonObject mods = preset.getAsJsonObject("modules");
        // 1.8.9 places HUD elements differently: from there, take switches and settings but not positions
        boolean otherFamily = preset.has("game") && preset.get("game").getAsString().startsWith("1.8");
        int n = 0;
        for (Module m : Modules.all()) {
            JsonObject o = null;
            if (mods.has(m.id) && mods.get(m.id).isJsonObject()) o = mods.getAsJsonObject(m.id);
            else for (String k : mods.keySet()) {           // another version's id: match the display name
                JsonElement v = mods.get(k);
                if (v.isJsonObject() && v.getAsJsonObject().has("name")
                        && v.getAsJsonObject().get("name").getAsString().equalsIgnoreCase(m.getName())) { o = v.getAsJsonObject(); break; }
            }
            if (o == null) continue;
            if (otherFamily) {
                o = o.deepCopy();
                for (String k : new String[]{"x", "y", "ax", "ay", "ox", "oy"}) o.remove(k);
            }
            try { m.load(o); n++; } catch (Exception ignored) {}
        }
        Config.hudPreset = "";
        if (preset.has("client") && preset.get("client").isJsonObject()) applyClient(preset.getAsJsonObject("client"));
        Config.save();
        return n;
    }

    /** Writes the current setup to Downloads as "<name>.sunpreset" for sharing. */
    public static File export(String name) throws Exception {
        String n = clean(name);
        File out = new File(com.sunclient.util.FilePick.downloads(), n + "." + EXT);
        for (int i = 2; out.exists(); i++) out = new File(out.getParentFile(), n + " " + i + "." + EXT);
        Files.writeString(out.toPath(), GSON.toJson(snapshot(n)), StandardCharsets.UTF_8);
        return out;
    }

    /** Copies a preset file into your presets (under its own name) and applies it. Returns its name. */
    public static String importFile(File f) throws Exception {
        JsonObject p = read(f);
        String base = p.has("name") ? p.get("name").getAsString() : f.getName().replaceAll("\\.[^.]*$", "");
        String n = freeName(base);
        p.addProperty("name", n);
        Files.createDirectories(dir());
        Files.writeString(dir().resolve(n + "." + EXT), GSON.toJson(p), StandardCharsets.UTF_8);
        apply(p);
        return n;
    }

    public static void delete(String name) {
        try { Files.deleteIfExists(dir().resolve(clean(name) + "." + EXT)); } catch (Exception ignored) {}
    }

    public static String lower(String s) { return s.toLowerCase(Locale.ROOT); }
}
