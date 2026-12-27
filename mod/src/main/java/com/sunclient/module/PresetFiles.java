package com.sunclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sunclient.SunClient;
import com.sunclient.util.FilePick;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Your own presets: every Solar mod's switch, settings and HUD position, saved as a .sunpreset file (JSON) in
 * config/sun/presets. Export writes one to Downloads to share; Import reads one (also from 1.21.11 or 26.3: mods are
 * matched by id, then by name; HUD positions only carry over between 1.8.9 presets).
 */
public final class PresetFiles {
    private PresetFiles() {}

    public static final String EXT = "sunpreset";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public static File dir() { return new File(Minecraft.getMinecraft().mcDataDir, "config/sun/presets"); }

    public static List<String> list() {
        List<String> out = new ArrayList<String>();
        File[] fs = dir().listFiles();
        if (fs != null) for (File f : fs) if (f.getName().endsWith("." + EXT)) out.add(f.getName().substring(0, f.getName().length() - EXT.length() - 1));
        Collections.sort(out, String.CASE_INSENSITIVE_ORDER);
        return out;
    }

    public static JsonObject snapshot(String name) {
        JsonObject root = new JsonObject();
        root.addProperty("sunPreset", 1);
        root.addProperty("name", name);
        root.addProperty("game", "1.8.9");
        JsonObject mods = new JsonObject();
        for (Module m : SunClient.modules.all()) {
            JsonObject o = new JsonObject();
            m.save(o);
            o.addProperty("name", m.getName());
            mods.add(m.getId(), o);
        }
        root.add("modules", mods);
        root.add("client", clientSnapshot());
        return root;
    }

    /** Fields of ClientSettings that belong to the account or this computer, never written to a preset. */
    private static final java.util.Set<String> CLIENT_EXCLUDED = new java.util.HashSet<String>(java.util.Arrays.asList(
            "party", "friends", "unlocked", "best", "youLead", "crosshairPacksAsked",
            "lastMenu", "menuQuery", "menuMod", "menuChip", "menuScroll", "preset",
            "retina", "borderless", "lowResWorld"));

    /** Solar's own settings (theme, look, cosmetics outfit, HUD style choices), minus account and display-specific ones. */
    static JsonObject clientSnapshot() {
        JsonObject all = GSON.toJsonTree(com.sunclient.config.ClientSettings.get()).getAsJsonObject();
        JsonObject out = new JsonObject();
        for (Map.Entry<String, JsonElement> e : all.entrySet())
            if (!CLIENT_EXCLUDED.contains(e.getKey())) out.add(e.getKey(), e.getValue());
        return out;
    }

    /** Copies the preset's client section into ClientSettings, field by field (unknown or excluded keys are ignored). */
    static void applyClient(JsonObject c) {
        com.sunclient.config.ClientSettings cs = com.sunclient.config.ClientSettings.get();
        for (Map.Entry<String, JsonElement> e : c.entrySet()) {
            if (CLIENT_EXCLUDED.contains(e.getKey())) continue;
            try {
                java.lang.reflect.Field f = com.sunclient.config.ClientSettings.class.getDeclaredField(e.getKey());
                if (java.lang.reflect.Modifier.isStatic(f.getModifiers()) || java.lang.reflect.Modifier.isFinal(f.getModifiers())) continue;
                f.setAccessible(true);
                f.set(cs, GSON.fromJson(e.getValue(), f.getGenericType()));
            } catch (Exception ignored) {}
        }
        cs.save();
    }

    private static String clean(String name) {
        String n = name.replaceAll("[\\\\/:*?\"<>|]", "").trim();
        return n.isEmpty() ? "Preset" : n.length() > 32 ? n.substring(0, 32) : n;
    }

    private static void write(File f, JsonObject o) throws Exception {
        f.getParentFile().mkdirs();
        Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8");
        try { w.write(GSON.toJson(o)); } finally { w.close(); }
    }

    public static String save(String name) throws Exception {
        String n = clean(name);
        write(new File(dir(), n + "." + EXT), snapshot(n));
        return n;
    }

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
        Reader r = new InputStreamReader(new FileInputStream(f), "UTF-8");
        try {
            JsonElement e = new JsonParser().parse(r);
            if (!e.isJsonObject() || !e.getAsJsonObject().has("modules")) throw new IllegalArgumentException("Not a Sun Client preset");
            return e.getAsJsonObject();
        } finally { r.close(); }
    }

    public static int apply(String name) throws Exception { return apply(read(new File(dir(), clean(name) + "." + EXT))); }

    public static int apply(JsonObject preset) {
        ProfileTracker.begin();
        try { return applyQuiet(preset); } finally { ProfileTracker.end(); }
    }

    private static int applyQuiet(JsonObject preset) {
        JsonObject mods = preset.getAsJsonObject("modules");
        boolean sameFamily = !preset.has("game") || preset.get("game").getAsString().startsWith("1.8");
        int n = 0;
        for (Module m : SunClient.modules.all()) {
            JsonObject o = null;
            if (mods.has(m.getId()) && mods.get(m.getId()).isJsonObject()) o = mods.getAsJsonObject(m.getId());
            else for (Map.Entry<String, JsonElement> e : mods.entrySet()) {
                JsonElement v = e.getValue();
                if (v.isJsonObject() && v.getAsJsonObject().has("name")
                        && v.getAsJsonObject().get("name").getAsString().equalsIgnoreCase(m.getName())) { o = v.getAsJsonObject(); break; }
            }
            if (o == null) continue;
            if (!sameFamily) {
                JsonObject c = new JsonObject();
                for (Map.Entry<String, JsonElement> e : o.entrySet())
                    if (!e.getKey().matches("x|y|ax|ay|ox|oy|scale")) c.add(e.getKey(), e.getValue());
                o = c;
            }
            try {
                boolean was = m.isEnabled();
                m.load(o);
                if (m.isEnabled() != was) { boolean now = m.isEnabled(); m.setEnabledRaw(was); m.setEnabled(now); }
                n++;
            } catch (Exception ignored) {}
        }
        HudPresets.active = "";
        if (preset.has("client") && preset.get("client").isJsonObject()) applyClient(preset.getAsJsonObject("client"));
        SunClient.config.save(SunClient.modules);
        return n;
    }

    public static File export(String name) throws Exception {
        String n = clean(name);
        File out = new File(FilePick.downloads(), n + "." + EXT);
        for (int i = 2; out.exists(); i++) out = new File(out.getParentFile(), n + " " + i + "." + EXT);
        write(out, snapshot(n));
        return out;
    }

    public static String importFile(File f) throws Exception {
        JsonObject p = read(f);
        String base = p.has("name") ? p.get("name").getAsString() : f.getName().replaceAll("\\.[^.]*$", "");
        String n = freeName(base);
        p.addProperty("name", n);
        write(new File(dir(), n + "." + EXT), p);
        apply(p);
        return n;
    }

    public static void delete(String name) { new File(dir(), clean(name) + "." + EXT).delete(); }
}
