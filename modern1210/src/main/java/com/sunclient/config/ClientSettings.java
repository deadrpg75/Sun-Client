package com.sunclient.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Solar Settings (config/sunclient.json "client"): the same options as 1.8.9's Sun Client, plus the 1.21.11 ones.
 * Every public non-static field is saved and loaded by name.
 */
public final class ClientSettings {
    private static final ClientSettings INSTANCE = new ClientSettings();
    public static ClientSettings get() { return INSTANCE; }

    public static final String[] THEMES = {"Auto", "Sunrise", "Sunset"};
    public static final String[] CLICK_SOUNDS = {"Classic", "Soft", "Pop", "Chime", "Off"};
    public static final String[] SKIN_SOURCES = {"Online", "Default"};
    public static final String[] PHOTOS = {"Cherry Grove"};

    /** "Auto" (macOS light / dark), "Sunrise" or "Sunset". */
    public String theme = "Auto";
    /** Solar Mods background: "Translucent" or "Semi-solid", an opacity (percent) for each, and a tint (see ui.MenuStyle). */
    public String menuBackground = "Translucent", menuTint = "Graphite";
    /** Liquid glass panels, the sunrise when the HUD editor opens, and what Solar Mods remembers. */
    public boolean liquidGlass = true, sunIntro = true, rememberSearch = true, reopenMenu = false;
    /** Right Shift opens the HUD layout with the small menu in the middle since 0.1.8: "Reopen last page" went off once for everyone. */
    public boolean hudFirst = true;
    /** Look options (ui/Look): accent scheme, corners, buttons, switches, cards, edges, glass blur. */
    public String lookScheme = "Sunset", lookCorners = "Round", lookButtons = "Pill", lookToggles = "Switch", lookCards = "Raised", lookEdges = "Hairline", glassBlur = "Soft", lookSize = "Normal", lookHeadings = "Sora";
    public String lastMenu = "", menuQuery = "", menuMod = "";
    public int menuChip = 0;
    public float menuScroll = 0;
    public int menuTranslucent = 62, menuSolid = 92;
    /** Where SunNet party invites pop up in game (one of CORNERS). */
    public String invitePopup = "Top right";
    public static final String[] CORNERS = {"Top left", "Top right", "Bottom left", "Bottom right"};
    public String sunriseStyle = "Classic", sunsetStyle = "Classic";
    public String clickSound = "Classic";
    public int uiVolume = 100;
    public boolean menuMusic = true;
    /** Silence the game while its window isn't in front (Solar Settings → Sound). */
    public boolean muteUnfocused = true;
    public boolean radialPause = true;     // Esc menu: Solar glass (ui/PauseRadial), or Minecraft's own menu with our buttons
    /** Key bindings made of two keys (hooks/Chords): "binding=held,main|...". */
    public String chords = "";
    public String skinSource = "Online";
    public boolean showSkin = true;
    public String titlePhoto = "Cherry Grove";
    public int cherryView = 0;
    public boolean sharpText = true;
    /** Solar Sprint best score (distance and gold ingots). */
    public int bestSprint = 0;
    /** Flappy Blocks best scores: Easy, Normal, Hard, Insane. */
    public int[] bestFlappy = new int[4];
    /** What you fly with in Flappy Blocks and Ghost Glide: "" = elytra, else the id of wings you own. */
    public String gameWings = "";
    /** Minigames: sound effects and music, each with a mute button in the game's corner. */
    public boolean gameSounds = true, gameMusic = true;
    /** Retina on macOS: with lowResWorld ("Menus only", the default) menus, HUD and lyrics are 2x and the world 1x. */
    public boolean retina = true;
    public boolean lowResWorld = true;
    /** Solar Mods colour view: "fps" or "quality". */
    public String impactView = "fps";
    public String preset = "";
    /** Solar Flare's Auto shader resolution: the width in pixels it settled on (0 = no limit) and the pack + FPS that was for. */
    public int shaderWidth = 0;
    public String shaderWidthFor = "";
    /** Sun Client lobby instead of the vanilla title screen. */
    public boolean titleScreen = true;
    /** Sun Client's own video settings page instead of Minecraft's / Sodium's (ui/VideoScreen). */
    public boolean sunVideo = true;
    /** The quality preset picked last in Video Settings ("" = your own settings). */
    public String videoPreset = "";
    /** HUD text: "Minecraft" (pixel font) or "Inter". */
    public String hudFont = "Minecraft";
    public int hudRadius = 0;
    public boolean fpsInTitle = false;
    public boolean welcomed = false;
    public String pose = "stand", cape = "none", spawnStyle = "none";
    /** Cosmetics (Right Shift → Cosmetics): the ☀ by your name tag, its colour, the inventory button, others' icons. */
    public boolean nametagIcon = true, othersIcons = true, othersCapes = true;
    public String iconColor = "Gold", invIcon = "Above";
    /** Worn cosmetics besides the cape ("wings:luna,halo:gilded,pet:fox") and what you own from the Sunmarket ("wings:seraph,..."). */
    public String outfit = "", unlocked = "";

    /** Open sections of the mods' options pages: "skybeat:sky,skybeat:lyrics" (module/Section). */
    public String openSections = "";

    public boolean sectionOpen(String key) { return ("," + openSections + ",").contains("," + key + ","); }

    public void foldSection(String key) {
        if (sectionOpen(key)) {
            String s = ("," + openSections + ",").replace("," + key + ",", ",");
            openSections = s.length() <= 1 ? "" : s.substring(1, s.length() - 1);
        } else openSections = openSections.isEmpty() ? key : openSections + "," + key;
        persist();
    }

    public boolean isUnlocked(String key) {
        for (String k : unlocked.split(",")) if (k.equals(key)) return true;
        return false;
    }

    public void unlock(String key) {
        if (isUnlocked(key)) return;
        unlocked = unlocked.isEmpty() ? key : unlocked + "," + key;
        persist();
    }

    public boolean hudInter() { return "Inter".equals(hudFont); }
    public int hudRound() { return Math.max(0, Math.min(8, hudRadius)); }
    public boolean clickSounds() { return !"Off".equals(clickSound); }

    /** Marks the config for saving (written by Config shortly after). */
    public void persist() { Config.dirty(); }

    /** Reads only the Retina flag from the config file (the window is made before Sun Client starts). */
    public static boolean peekRetina() {
        try {
            java.nio.file.Path f = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("sunclient.json");
            if (!java.nio.file.Files.isRegularFile(f)) return true;
            JsonObject root = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f)).getAsJsonObject();
            JsonObject c = root.getAsJsonObject("client");
            return c == null || !c.has("retina") || c.get("retina").getAsBoolean();
        } catch (Exception e) {
            return true;
        }
    }

    public static boolean peekLowResWorld() {
        try {
            java.nio.file.Path f = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("sunclient.json");
            JsonObject c = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f)).getAsJsonObject().getAsJsonObject("client");
            return c == null || !c.has("lowResWorld") || c.get("lowResWorld").getAsBoolean();
        } catch (Exception e) {
            return true;
        }
    }

    /** Keeps Sodium Extra's "Reduce resolution on macOS" in step with Retina (it does the 1x job when installed). */
    public void syncRetina() {
        try {
            java.nio.file.Path f = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("sodium-extra-options.json");
            if (!java.nio.file.Files.isRegularFile(f)) return;
            JsonObject root = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(f)).getAsJsonObject();
            JsonObject extra = root.getAsJsonObject("extra_settings");
            if (extra == null) return;
            extra.addProperty("reduce_resolution_on_mac", false);   // Sun Client does the 1x switching itself
            java.nio.file.Files.writeString(f, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (Exception ignored) {}
    }

    JsonObject save() {
        JsonObject o = new JsonObject();
        for (Field f : getClass().getFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            try {
                Object v = f.get(this);
                if (v instanceof Boolean) o.addProperty(f.getName(), (Boolean) v);
                else if (v instanceof Number) o.addProperty(f.getName(), (Number) v);
                else if (v instanceof String) o.addProperty(f.getName(), (String) v);
            } catch (Exception ignored) {}
        }
        return o;
    }

    void load(JsonObject o) {
        if (o == null) return;
        for (Field f : getClass().getFields()) {
            if (Modifier.isStatic(f.getModifiers()) || !o.has(f.getName())) continue;
            try {
                JsonElement e = o.get(f.getName());
                if (f.getType() == boolean.class) f.setBoolean(this, e.getAsBoolean());
                else if (f.getType() == int.class) f.setInt(this, e.getAsInt());
                else if (f.getType() == String.class) f.set(this, e.getAsString());
            } catch (Exception ignored) {}
        }
        if (!o.has("hudFirst")) reopenMenu = false;
    }
}
