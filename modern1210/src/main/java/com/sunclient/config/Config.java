package com.sunclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sunclient.SunClient;
import com.sunclient.module.Module;
import com.sunclient.module.Modules;
import com.sunclient.module.Presets;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * config/sunclient.json: {"client": {...}, "modules": {"fps": {"enabled": true, "x": ..}, ..}, "preset": "Sword"}.
 * The launcher may add "pendingPreset" (a kit picked when the instance was made): it's applied once on start.
 */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile boolean dirty;
    private static long lastSave;
    public static String preset = "";
    /** The HUD preset picked in Solar Mods (Minimalist, PvP, …), "" for none. */
    public static String hudPreset = "";
    /** Your own profile in use (ProfileTracker), "" for none. */
    public static String profile = "";

    private Config() {}

    public static Path file() { return FabricLoader.getInstance().getConfigDir().resolve("sunclient.json"); }

    public static void dirty() { dirty = true; }

    public static void load() {
        Path f = file();
        JsonObject root = null;
        if (Files.isRegularFile(f)) {
            try {
                JsonElement e = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
                if (e.isJsonObject()) root = e.getAsJsonObject();
            } catch (Exception ex) {
                SunClient.LOG.warn("Couldn't read {}: {}", f, ex.toString());
            }
        }
        if (root == null) return;
        ClientSettings.get().load(root.getAsJsonObject("client"));
        JsonObject mods = root.has("modules") && root.get("modules").isJsonObject() ? root.getAsJsonObject("modules") : null;
        if (mods != null) for (Module m : Modules.all()) {
            JsonElement o = mods.get(m.id);
            if (o != null && o.isJsonObject()) {
                try { m.load(o.getAsJsonObject()); } catch (Exception ex) { SunClient.LOG.warn("Bad settings for {}: {}", m.id, ex.toString()); }
            }
        }
        if (root.has("preset")) preset = root.get("preset").getAsString();
        if (root.has("hudPreset")) hudPreset = root.get("hudPreset").getAsString();
        if (root.has("profile")) profile = root.get("profile").getAsString();
        if (root.has("pendingPreset")) {
            String p = root.get("pendingPreset").getAsString();
            if (Presets.apply(p)) SunClient.LOG.info("Applied the {} preset", p);
            dirty = true;
        }
    }

    /** Saves if something changed (called every tick; writes at most every 2 seconds). */
    public static void tick() {
        com.sunclient.module.ProfileTracker.tick();
        if (!dirty) return;
        long now = System.currentTimeMillis();
        if (now - lastSave < 2000) return;
        save();
    }

    public static synchronized void save() {
        if (Boolean.getBoolean("sunclient.autotest")) return;       // a test run changes settings: never keep them
        dirty = false;
        lastSave = System.currentTimeMillis();
        JsonObject root = new JsonObject();
        root.add("client", ClientSettings.get().save());
        JsonObject mods = new JsonObject();
        for (Module m : Modules.all()) mods.add(m.id, m.save());
        root.add("modules", mods);
        root.addProperty("preset", preset);
        root.addProperty("hudPreset", hudPreset);
        root.addProperty("profile", profile);
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("sunclient.json.tmp");
            Files.writeString(tmp, GSON.toJson(root), StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            SunClient.LOG.warn("Couldn't save {}: {}", f, e.toString());
        }
    }
}
