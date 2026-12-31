package com.sunclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sunclient.SunClient;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.Charset;

/**
 * Sun Settings (theme, sounds, skin, title photo), saved to config/sun-client.json in the instance.
 * Plain fields so Gson can read and write them directly.
 */
public final class ClientSettings {
    public static final String[] THEMES = {"Auto", "Sunrise", "Sunset"};
    public static final String[] CLICK_SOUNDS = {"Classic", "Soft", "Pop", "Chime", "Off"};
    public static final String[] SKIN_SOURCES = {"Online", "Custom file", "Default"};
    public static final String[] PHOTOS = {"Cherry Grove", "Lakeside", "Custom file", "Game panorama"};

    public String theme = "Auto";
    /** Sub-theme for each theme (see Theme.SUNRISE_STYLES / SUNSET_STYLES). */
    public String sunriseStyle = "Classic", sunsetStyle = "Classic";
    public String clickSound = "Classic";
    public int uiVolume = 100;            // percent
    public boolean menuMusic = true;
    /** Silence the game while its window isn't in front (Solar Settings → Sound). */
    public boolean muteUnfocused = true;
    public boolean radialPause = true;     // Esc menu: Solar glass (gui/PauseRadial), or Minecraft's own menu with our buttons
    /** Key bindings made of two keys (util/Chords): "binding=held,main|...". */
    public String chords = "";
    /** The Minigames key moved from G to M once. */
    public boolean minigamesOnM = false;
    public String skinSource = "Online";
    public boolean showSkin = true;
    /** Kept so older files still load; the turning model was removed. */
    public boolean spinSkin = false;
    /** Online skin: whose ("" = your username). Set in the Solarium (locker). */
    public String skinName = "";
    /** Lobby look (see gui.lobby.Looks): pose, spawn-in style, cape. */
    public String pose = "stand", spawnStyle = "none", cape = "none";
    /** Cosmetics (Right Shift → Cosmetics): the sun by your name tag, its colour, the inventory button, others' icons. */
    public boolean nametagIcon = true, othersIcons = true, othersCapes = true;
    public String iconColor = "Gold", invIcon = "Above";
    /** Party (up to 3 others) and friends, added by share code or username. Prototype: kept on this computer. */
    public java.util.List<Member> party = new java.util.ArrayList<Member>();
    public java.util.List<Member> friends = new java.util.ArrayList<Member>();
    /** Cosmetics won in minigames (e.g. "wings"), and best minigame scores. */
    public java.util.List<String> unlocked = new java.util.ArrayList<String>();
    /** Open sections of the mods' options pages: "skybeat:sky,skybeat:lyrics" (module/Section). */
    public String openSections = "";

    public boolean sectionOpen(String key) { return ("," + openSections + ",").contains("," + key + ","); }

    public void foldSection(String key) {
        if (sectionOpen(key)) {
            String s = ("," + openSections + ",").replace("," + key + ",", ",");
            openSections = s.length() <= 1 ? "" : s.substring(1, s.length() - 1);
        } else openSections = openSections.isEmpty() ? key : openSections + "," + key;
        save();
    }

    /** Worn cosmetics besides the cape: "wings:luna,halo:gilded,pet:fox" (cosmetic/Fit). */
    public String outfit = "";
    public java.util.Map<String, Integer> best = new java.util.HashMap<String, Integer>();
    /** Minigames: sound effects and music, each with a mute button in the game's corner. */
    public boolean gameSounds = true, gameMusic = true;
    /** What you fly with in Flappy Blocks and Ghost Glide: "" = elytra, else the id of wings you own. */
    public String gameWings = "";
    /** You lead the party (others can be promoted too). */
    public boolean youLead = true;

    /** Someone in your party or friends list, as their share code described them. */
    public static final class Member {
        public String name = "", skin = "", pose = "stand", cape = "none";
        public boolean leader;
        public long added;

        public Member() {}

        public Member(String name) { this.name = name; this.skin = name; this.added = System.currentTimeMillis(); }
    }
    public String titlePhoto = "Cherry Grove";
    public int cherryView = 0;            // which of the cherry grove renders is showing
    public boolean sharpText = true;      // Inter in Sun menus; off = Minecraft's pixel font
    public boolean hdMenuText = true;     // Minecraft's menus use the sharp font too
    public boolean retina = true;         // full-resolution rendering on Retina Macs (applies on restart)
    public boolean lowResWorld = true;
    public boolean borderless = true;     // Windows: fullscreen as a borderless window (fast Alt-Tab) instead of exclusive mode    // lowResWorld, with retina: "Menus only" = the world at 1x under 2x menus, HUD and lyrics
    /** Sun Mods colour view: "fps" (green = more FPS) or "quality" (green = best picture). */
    public String impactView = "fps";
    /** Solar Mods background: "Translucent" or "Semi-solid", an opacity (percent) for each, and a tint (see gui.MenuStyle). */
    public String menuBackground = "Translucent", menuTint = "Graphite";
    /** Liquid glass panels, the sunrise when the HUD editor opens, and what Solar Mods remembers. */
    public boolean liquidGlass = true, sunIntro = true, rememberSearch = true, reopenMenu = false;
    /** Right Shift opens the HUD layout with the small menu in the middle since 0.1.8: "Reopen last page" went off once for everyone. */
    public boolean hudFirst = false;
    /** Look options (gui/Look): accent scheme, corners, buttons, switches, cards, edges, glass blur. */
    public String lookScheme = "Sunset", lookCorners = "Round", lookButtons = "Pill", lookToggles = "Switch", lookCards = "Raised", lookEdges = "Hairline", glassBlur = "Soft", lookSize = "Normal", lookHeadings = "Sora";
    public String lastMenu = "", menuQuery = "", menuMod = "";
    public int menuChip = 0;
    public float menuScroll = 0;
    public int menuTranslucent = 62, menuSolid = 92;
    /** Where SunNet party invites pop up in game (one of CORNERS). */
    public String invitePopup = "Top right";
    public static final String[] CORNERS = {"Top left", "Top right", "Bottom left", "Bottom right"};
    /** The last preset applied from Sun Mods ("" = none yet). */
    public String preset = "";
    /** Your current profile (a preset file in config/sun/presets), "" while a built-in preset is active. */
    public String profile = "";
    /** The Sun logo left of Sun Client players in the tab list (names indented so they line up). */
    public boolean tabLogos = true;
    /** Resource pack crosshairs already offered for the library (see util.PackCrosshair). */
    public java.util.List<String> crosshairPacksAsked = new java.util.ArrayList<String>();

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static ClientSettings instance;

    public static ClientSettings get() {
        if (instance == null) instance = load();
        return instance;
    }

    public static File dir() {
        File d = new File(Minecraft.getMinecraft().mcDataDir, "config/sun");
        d.mkdirs();
        return d;
    }

    private static File file() { return new File(Minecraft.getMinecraft().mcDataDir, "config/sun-client.json"); }

    private static ClientSettings load() {
        com.sunclient.SunClient.migrateOldNames(Minecraft.getMinecraft().mcDataDir);
        File f = file();
        if (f.isFile()) {
            Reader r = null;
            try {
                r = new InputStreamReader(new FileInputStream(f), UTF8);
                ClientSettings s = GSON.fromJson(r, ClientSettings.class);
                if (s != null) return s.sanitized();
            } catch (Exception e) {
                SunClient.LOG.warn("Could not read {}, using defaults", f, e);
            } finally {
                try { if (r != null) r.close(); } catch (Exception ignored) {}
            }
        }
        ClientSettings fresh = new ClientSettings();
        fresh.hudFirst = true;
        return fresh;
    }

    private ClientSettings sanitized() {
        if (!hudFirst) { hudFirst = true; reopenMenu = false; }
        // before Sun Client: Mist and Dune were the light themes, Midnight and Ember the dark ones
        if ("Mist".equals(theme) || "Dune".equals(theme)) theme = "Sunrise";
        if ("Midnight".equals(theme) || "Ember".equals(theme)) theme = "Sunset";
        theme = pick(theme, THEMES);
        clickSound = pick(clickSound, CLICK_SOUNDS);
        skinSource = pick(skinSource, SKIN_SOURCES);
        titlePhoto = pick(titlePhoto, PHOTOS);
        uiVolume = Math.max(0, Math.min(100, uiVolume));
        if (party == null) party = new java.util.ArrayList<Member>();
        if (unlocked == null) unlocked = new java.util.ArrayList<String>();
        if (outfit == null) outfit = "";
        if (chords == null) chords = "";
        if (openSections == null) openSections = "";
        if (best == null) best = new java.util.HashMap<String, Integer>();
        if (friends == null) friends = new java.util.ArrayList<Member>();
        if (skinName == null) skinName = "";
        if (pose == null) pose = "stand";
        if (spawnStyle == null) spawnStyle = "none";
        if (cape == null) cape = "none";
        if (iconColor == null) iconColor = "Gold";
        if (invIcon == null) invIcon = "Above";
        while (party.size() > 3) party.remove(party.size() - 1);
        return this;
    }

    private static String pick(String v, String[] options) {
        for (String o : options) if (o.equals(v)) return v;
        return options[0];
    }

    public void save() {
        File f = file();
        Writer w = null;
        try {
            f.getParentFile().mkdirs();
            w = new OutputStreamWriter(new FileOutputStream(f), UTF8);
            w.write(GSON.toJson(this));
        } catch (Exception e) {
            SunClient.LOG.warn("Could not save {}", f, e);
        } finally {
            try { if (w != null) w.close(); } catch (Exception ignored) {}
        }
    }

    /** Next option after {@code current} in {@code options}. */
    public static String cycle(String current, String[] options, int dir) {
        int i = 0;
        for (int k = 0; k < options.length; k++) if (options[k].equals(current)) i = k;
        return options[(i + dir + options.length) % options.length];
    }
}
