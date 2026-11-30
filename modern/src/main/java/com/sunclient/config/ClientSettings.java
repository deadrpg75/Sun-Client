package com.sunclient.config;

import com.google.gson.JsonObject;

/** Solar Settings: the client-wide options (config/sunclient.json "client"). */
public final class ClientSettings {
    private static final ClientSettings INSTANCE = new ClientSettings();
    public static ClientSettings get() { return INSTANCE; }

    /** "Auto" (macOS light / dark), "Sunrise" or "Sunset". */
    public String theme = "Auto";
    /** HUD text: "Minecraft" (pixel font) or "Inter". */
    public String hudFont = "Minecraft";
    /** Corner radius of HUD boxes in GUI units (0 = square, like most PvP HUDs). */
    public int hudRadius = 0;
    /** Sun Client title screen instead of the vanilla one. */
    public boolean titleScreen = true;
    /** Title screen scene: "Auto" follows the theme, else a scene name. */
    public String scene = "Auto";
    public boolean clickSounds = true;
    /** Retina (2x) rendering on macOS: off renders at 1x for much higher FPS. Applies on restart. */
    public boolean retina = false;
    /** Shows the FPS of the last second in the window title (for benchmarks). */
    public boolean fpsInTitle = false;
    /** The guided first-start tips were shown. */
    public boolean welcomed = false;

    /** Reads only the Retina flag from the config file (the window is made before Sun Client starts). */
    public static boolean peekRetina() {
        try {
            java.nio.file.Path f = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("sunclient.json");
            if (!java.nio.file.Files.isRegularFile(f)) return false;
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f)).getAsJsonObject();
            com.google.gson.JsonObject c = root.getAsJsonObject("client");
            return c != null && c.has("retina") && c.get("retina").getAsBoolean();
        } catch (Exception e) {
            return false;
        }
    }

    /** Keeps Sodium Extra's "Reduce resolution on macOS" in step with Retina (it does the 1x job when installed). */
    public void syncRetina() {
        try {
            java.nio.file.Path f = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("sodium-extra-options.json");
            if (!java.nio.file.Files.isRegularFile(f)) return;
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f)).getAsJsonObject();
            com.google.gson.JsonObject extra = root.getAsJsonObject("extra_settings");
            if (extra == null) return;
            extra.addProperty("reduce_resolution_on_mac", !retina);
            java.nio.file.Files.writeString(f, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (Exception ignored) {}
    }

    public boolean hudInter() { return "Inter".equals(hudFont); }
    public int hudRound() { return Math.max(0, Math.min(8, hudRadius)); }

    JsonObject save() {
        JsonObject o = new JsonObject();
        o.addProperty("theme", theme);
        o.addProperty("hudFont", hudFont);
        o.addProperty("hudRadius", hudRadius);
        o.addProperty("titleScreen", titleScreen);
        o.addProperty("scene", scene);
        o.addProperty("clickSounds", clickSounds);
        o.addProperty("retina", retina);
        o.addProperty("fpsInTitle", fpsInTitle);
        o.addProperty("welcomed", welcomed);
        return o;
    }

    void load(JsonObject o) {
        if (o == null) return;
        try {
            if (o.has("theme")) theme = o.get("theme").getAsString();
            if (o.has("hudFont")) hudFont = o.get("hudFont").getAsString();
            if (o.has("hudRadius")) hudRadius = o.get("hudRadius").getAsInt();
            if (o.has("titleScreen")) titleScreen = o.get("titleScreen").getAsBoolean();
            if (o.has("scene")) scene = o.get("scene").getAsString();
            if (o.has("clickSounds")) clickSounds = o.get("clickSounds").getAsBoolean();
            if (o.has("retina")) retina = o.get("retina").getAsBoolean();
            if (o.has("fpsInTitle")) fpsInTitle = o.get("fpsInTitle").getAsBoolean();
            if (o.has("welcomed")) welcomed = o.get("welcomed").getAsBoolean();
        } catch (Exception ignored) {}
    }
}
