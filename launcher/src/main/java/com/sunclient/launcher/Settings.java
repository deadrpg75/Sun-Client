package com.sunclient.launcher;

import java.io.*;
import java.util.Properties;

final class Settings {
    String username = "Player";
    int memoryMb = 3072;
    String javaPath = "";
    boolean hideWhilePlaying = true;
    /** While the game runs: clicking Sun Client (Dock, taskbar, tray) or opening it again shows the launcher. */
    String selectedInstance = "";
    /** --instance on the command line (tests, desktop icons): that run plays it, but the saved choice stays. */
    transient String savedInstance;
    String backgroundImage = "";
    String curseforgeKey = "";
    /** Apple Silicon Macs: run the game natively (arm64 Java 8 + Sun's arm64 LWJGL) instead of under Rosetta. */
    boolean nativeArm64 = true;
    /** Same video / OptiFine / Sun settings in every instance (see SettingsSync). */
    boolean syncSettings = true;
    /** Each account keeps its own settings, key binds, worlds and servers (AccountData). */
    boolean perAccount;
    /** Mods move to the newest version for their Minecraft version before Play (ModUpdates). */
    boolean updateMods = true;
    /** Launcher look: "Auto" (follows macOS light / dark), "Sunrise" or "Sunset". */
    String theme = "Auto";
    /** Show the Sunrise | Sunset switch in the corner. */
    boolean themeSwitch = true;
    /**
     * Dock / taskbar icon: "Theme" follows the launcher's Sunrise / Sunset look, "Auto" the system's light or dark
     * mode, or always "Sunrise" / "Sunset". Saved as appIconMode (the old appIcon key defaulted to the system's).
     */
    String appIcon = "Theme";
    /** The guided tour ran (or was skipped). */
    boolean tourDone;
    /** The question about the keys early versions shipped with was answered (KeyReset). */
    boolean keysAsked;
    /** Asked once whether to bring packs, servers and worlds over from other launchers (Migrate). */
    boolean migrateAsked;
    /** Instances from before "Max FPS" meant Retina off were changed (MaxFps). */
    boolean maxFpsRetina, maxFpsRetina2;
    /** Updates: also offer pre-releases (every Sun Client release is one for now). */
    boolean betaUpdates = true;
    /** Windows: run the game on the dedicated GPU (per-program Windows graphics preference for its Java). */
    boolean dedicatedGpu = true;
    /** Version the user chose to skip in the update prompt ("" = none). */
    String skippedUpdate = "";
    /** Show this account's skin in game (offline names often have none); "" = your username's. */
    String skinName = "";
    /** Windows: Sun Client keeps its Start menu entry up to date; the question about it was asked. */
    String startMenu = "";                        // the .exe it points to, "" = no entry
    boolean startMenuAsked;
    /** What a desktop icon wanted to start when an update came first (Shortcuts); used once after the restart. */
    String openAfterUpdate = "";
    /** The first notification (which makes macOS ask for permission) was sent. */
    boolean notificationsAsked;
    /** Screensaver keeps the display awake: "ask" (first time), "yes" or "no". */
    String caffeinate = "ask";
    /** The Minecraft version picked in the launcher (GameVersion id); "" = the selected instance's. */
    String gameVersion = "";
    /** For the next launch only (Quick Play): a server to join straight away, "host" or "host:port". Not saved. */
    transient volatile String joinServer;
    /** For the next launch only (Restart): a singleplayer world's folder to open straight away. Not saved. */
    transient volatile String openWorld;
    /** Set only for one launch: the game runs the FPS finder (1.8.9) and quits. */
    transient volatile boolean findFps;
    /** Set for one launch by "Test all mods": the game runs the mod sweep, the instance's settings are put back after. */
    transient volatile boolean modSweep;
    /**
     * Quick Play tiles on Home, in order, separated by ";": "v:<version>" (that version's current instance),
     * "i:<instance id>", "s:<address>|<version>|<name>". Empty = the defaults (QuickPlay.DEFAULTS).
     */
    String quickPlay = "";
    /** Home's Play card: "instance" plays the selected instance, "server" joins {@link #playServer}. */
    String playMode = "instance";
    /** Loader of the last 1.8.9 instance played; new 1.8.9 instances use it (Instance.preferredLoader). */
    String lastLoader = Instance.LOADER_LEGACY_FABRIC;
    /** Play was pressed while the launcher updated itself: the new launcher starts the game once (then false). */
    boolean playAfterUpdate;
    /** The server the Play card joins, encoded like a Quick Play server tile ("address|version|name"). */
    String playServer = "";
    /** Last selected instance per version (version id -> instance id). */
    final java.util.Map<String, String> selectedFor = new java.util.HashMap<String, String>();

    /** Azure app client ID for Microsoft sign-in ("" = the one built in, if any). */
    String msClientId = "";
    /** Microsoft and offline accounts (accounts.json). */
    final Accounts accounts;
    /** Set by GameLauncher right before a launch; not saved. */
    transient Accounts.Session session;

    private final File file;

    Settings(Paths paths) {
        file = new File(paths.base, "launcher.properties");
        accounts = new Accounts(paths);
    }

    Settings load() {
        loadProperties();
        Microsoft.settingsClientId = msClientId;
        accounts.load(this);
        Instance.preferredLoader = lastLoader;
        return this;
    }

    private void loadProperties() {
        if (!file.isFile()) return;
        Properties p = new Properties();
        try {
            InputStream in = new FileInputStream(file);
            try { p.load(in); } finally { in.close(); }
            username = p.getProperty("username", username);
            memoryMb = Integer.parseInt(p.getProperty("memoryMb", String.valueOf(memoryMb)));
            javaPath = p.getProperty("javaPath", javaPath);
            hideWhilePlaying = Boolean.parseBoolean(p.getProperty("hideWhilePlaying", String.valueOf(hideWhilePlaying)));
            selectedInstance = p.getProperty("selectedInstance", selectedInstance);
            backgroundImage = p.getProperty("backgroundImage", backgroundImage);
            curseforgeKey = p.getProperty("curseforgeKey", curseforgeKey);
            nativeArm64 = Boolean.parseBoolean(p.getProperty("nativeArm64", String.valueOf(nativeArm64)));
            syncSettings = Boolean.parseBoolean(p.getProperty("syncSettings", String.valueOf(syncSettings)));
            perAccount = Boolean.parseBoolean(p.getProperty("perAccount", "false"));
            updateMods = Boolean.parseBoolean(p.getProperty("updateMods", String.valueOf(updateMods)));
            theme = p.getProperty("theme", theme);
            themeSwitch = Boolean.parseBoolean(p.getProperty("themeSwitch", String.valueOf(themeSwitch)));
            appIcon = p.getProperty("appIconMode", appIcon);
            String old = p.getProperty("appIcon", "");                  // a fixed icon picked before 0.5.6 stays
            if (p.getProperty("appIconMode") == null && ("Sunrise".equals(old) || "Sunset".equals(old))) appIcon = old;
            skinName = p.getProperty("skinName", skinName);
            startMenu = p.getProperty("startMenu", "");
            startMenuAsked = Boolean.parseBoolean(p.getProperty("startMenuAsked", "false"));
            openAfterUpdate = p.getProperty("openAfterUpdate", "");
            caffeinate = p.getProperty("caffeinate", caffeinate);
            gameVersion = p.getProperty("gameVersion", gameVersion);
            quickPlay = p.getProperty("quickPlay", quickPlay);
            playMode = p.getProperty("playMode", playMode);
            playAfterUpdate = Boolean.parseBoolean(p.getProperty("playAfterUpdate", "false"));
            lastLoader = Instance.LOADER_FORGE.equals(p.getProperty("lastLoader")) ? Instance.LOADER_FORGE : Instance.LOADER_LEGACY_FABRIC;
            playServer = p.getProperty("playServer", playServer);
            for (String k : p.stringPropertyNames())
                if (k.startsWith("selected.")) selectedFor.put(k.substring(9), p.getProperty(k));
            GameVersion.setMain(p.getProperty("mainVersions", ""));
            // 26.4 replaced 26.3 as the newest Sun Client version: what pointed at the old latest follows it
            if ("26.3".equals(gameVersion)) gameVersion = GameVersion.LATEST.id;
            quickPlay = quickPlay.replace("v:26.3;", "v:26.4;").replaceAll("v:26\\.3$", "v:26.4");
            notificationsAsked = Boolean.parseBoolean(p.getProperty("notificationsAsked", "false"));
            Opening.earlyAccess = Boolean.parseBoolean(p.getProperty("earlyAccess", "true"));
            maxFpsRetina = Boolean.parseBoolean(p.getProperty("maxFpsRetina", "false"));
            maxFpsRetina2 = Boolean.parseBoolean(p.getProperty("maxFpsRetina2", "false"));
            keysAsked = Boolean.parseBoolean(p.getProperty("keysAsked", "false"));
            migrateAsked = Boolean.parseBoolean(p.getProperty("migrateAsked", "false"));
            tourDone = Boolean.parseBoolean(p.getProperty("tourDone", String.valueOf(tourDone)));
            dedicatedGpu = Boolean.parseBoolean(p.getProperty("dedicatedGpu", String.valueOf(dedicatedGpu)));
            betaUpdates = Boolean.parseBoolean(p.getProperty("betaUpdates", String.valueOf(betaUpdates)));
            skippedUpdate = p.getProperty("skippedUpdate", skippedUpdate);
            msClientId = p.getProperty("msClientId", msClientId);
            CurseForge.apiKey = curseforgeKey;
        } catch (Exception ignored) {}
    }

    void save() {
        Properties p = new Properties();
        p.setProperty("username", username);
        p.setProperty("memoryMb", String.valueOf(memoryMb));
        p.setProperty("javaPath", javaPath);
        p.setProperty("hideWhilePlaying", String.valueOf(hideWhilePlaying));
        p.setProperty("selectedInstance", savedInstance != null ? savedInstance : selectedInstance);
        p.setProperty("backgroundImage", backgroundImage);
        p.setProperty("curseforgeKey", curseforgeKey);
        p.setProperty("nativeArm64", String.valueOf(nativeArm64));
        p.setProperty("syncSettings", String.valueOf(syncSettings));
        p.setProperty("perAccount", String.valueOf(perAccount));
        p.setProperty("updateMods", String.valueOf(updateMods));
        p.setProperty("theme", theme);
        p.setProperty("themeSwitch", String.valueOf(themeSwitch));
        p.setProperty("appIconMode", appIcon);
        if (!Opening.earlyAccess) p.setProperty("earlyAccess", "false");
        p.setProperty("maxFpsRetina", String.valueOf(maxFpsRetina));
        p.setProperty("maxFpsRetina2", String.valueOf(maxFpsRetina2));
        p.setProperty("keysAsked", String.valueOf(keysAsked));
        p.setProperty("migrateAsked", String.valueOf(migrateAsked));
        p.setProperty("tourDone", String.valueOf(tourDone));
        p.setProperty("dedicatedGpu", String.valueOf(dedicatedGpu));
        p.setProperty("betaUpdates", String.valueOf(betaUpdates));
        p.setProperty("skippedUpdate", skippedUpdate);
        p.setProperty("skinName", skinName);
        p.setProperty("startMenu", startMenu);
        p.setProperty("startMenuAsked", String.valueOf(startMenuAsked));
        p.setProperty("openAfterUpdate", openAfterUpdate);
        p.setProperty("notificationsAsked", String.valueOf(notificationsAsked));
        p.setProperty("caffeinate", caffeinate);
        p.setProperty("gameVersion", gameVersion);
        p.setProperty("mainVersions", GameVersion.mainCsv());
        p.setProperty("quickPlay", quickPlay);
        p.setProperty("playMode", playMode);
        p.setProperty("lastLoader", lastLoader);
        p.setProperty("playAfterUpdate", Boolean.toString(playAfterUpdate));
        p.setProperty("playServer", playServer);
        if (!msClientId.isEmpty()) p.setProperty("msClientId", msClientId);
        for (java.util.Map.Entry<String, String> e : selectedFor.entrySet()) p.setProperty("selected." + e.getKey(), e.getValue());
        CurseForge.apiKey = curseforgeKey;
        try {
            file.getParentFile().mkdirs();
            OutputStream out = new FileOutputStream(file);
            try { p.store(out, "Sun Client launcher"); } finally { out.close(); }
        } catch (IOException ignored) {}
    }

    /** The Java the game actually runs on: a native arm64 Java 8 when that mode is on and one exists. */
    String runtimeJava() {
        if (nativeArm64 && Platform.isAppleSilicon()) {
            String arm = Platform.findJava8Arm64();
            if (arm != null) return arm;
        }
        return javaPath;
    }
}
