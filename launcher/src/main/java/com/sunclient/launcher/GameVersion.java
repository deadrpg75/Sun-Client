package com.sunclient.launcher;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * The Minecraft versions Sun Client runs. Each one has its own mod loader, Java, bundled Sun Client mod,
 * default instance template and content filters (Modrinth / CurseForge).
 */
final class GameVersion {
    /** 1.8.9 Forge: the classic PvP version (OptiFine, Forge mods, Java 8). */
    static final GameVersion LEGACY = new GameVersion("1.8.9", "Forge", "forge", 8, "sun-client.jar", "maxfps",
            "Legacy PvP", "1.8.9 combat. Best FPS on Legacy Fabric, and the Solar lobby.", "11.15.1.2318");
    /** 1.21.11 Fabric: modern PvP (mace, spear, sword, axe, crystal) with Sodium, Iris and friends (Java 21). */
    static final GameVersion MODERN = new GameVersion("1.21.11", "Fabric", "fabric", 21, "sun-client-modern.jar", "maxfps-1.21.11",
            "Modern PvP", "1.21.11 combat. Sodium, Iris shaders, mace, sword and axe kits.", "0.20.1");

    /** 26.4 Fabric: the newest Minecraft (Java 25, SDL3 window), same Sun Client as 1.21.11. */
    static final GameVersion LATEST = new GameVersion("26.4", "Fabric", "fabric", 25, "sun-client-26.jar", "maxfps-26.4",
            "Latest PvP", "26.4, the newest Minecraft. Sodium, Iris shaders, every kit.", "0.20.1");

    /** What a 1.8.9 instance on Legacy Fabric can load, for Modrinth and CurseForge only (Instance.browse). */
    static final GameVersion LEGACY_FABRIC = new GameVersion("1.8.9", "Legacy Fabric", "legacy-fabric", 8, "sun-client-legacyfabric.jar", "maxfps",
            "Legacy PvP", "", "");

    /** Newest first, the way the version picker shows them. */
    static final GameVersion[] ALL = {LATEST, MODERN, LEGACY};

    final String id, loader, loaderKey;
    final int java;
    /** The Sun Client mod for this version inside the launcher jar (copied into mods/ as Addons.MOD_FILE). */
    final String modResource;
    /** Folder under /defaults/ with the Max FPS template of this version. */
    final String template;
    final String title, blurb;
    /** Default loader version (Forge build / Fabric Loader); the launcher picks the newest stable Fabric Loader when online. */
    final String loaderVersion;

    private GameVersion(String id, String loader, String loaderKey, int java, String modResource, String template,
                        String title, String blurb, String loaderVersion) {
        this.id = id;
        this.loader = loader;
        this.loaderKey = loaderKey;
        this.java = java;
        this.modResource = modResource;
        this.template = template;
        this.title = title;
        this.blurb = blurb;
        this.loaderVersion = loaderVersion;
    }

    /**
     * Older Fabric releases with a Solar build of their own, ported down from the 1.21.11 mod by tools/syncdown/sync.py.
     * Each entry: the Minecraft versions one jar covers, then that jar inside the launcher (its fabric.mod.json allows
     * exactly those versions). They use the 1.21.11 Max FPS template: its mods install in the build made for the version.
     */
    private static final String[][] FAMILIES = {
            {"1.21.9,1.21.10", "sun-client-1.21.10.jar"},
    };
    private static final java.util.Map<String, GameVersion> FAMILY = new java.util.HashMap<String, GameVersion>();

    /** The Solar build for an older Fabric release, or null when it has none. */
    static synchronized GameVersion family(String id) {
        GameVersion v = FAMILY.get(id);
        if (v != null) return v;
        for (String[] f : FAMILIES) {
            if (!Arrays.asList(f[0].split(",")).contains(id)) continue;
            v = new GameVersion(id, "Fabric", "fabric", 21, f[1], MODERN.template, "Minecraft " + id,
                    "Minecraft " + id + " with Fabric, Sodium and the Solar mods.", MODERN.loaderVersion);
            v.familyBuild = true;
            FAMILY.put(id, v);
            return v;
        }
        return null;
    }

    /** One of the FAMILIES versions (Solar on Fabric, but not 1.21.11 / 26.4). */
    boolean familyBuild;

    /** Every other Minecraft version from Mojang's manifest: plain vanilla, no loader, no Solar, no template. */
    private static final java.util.Map<String, GameVersion> VANILLA = new java.util.HashMap<String, GameVersion>();

    static synchronized GameVersion vanilla(String id) {
        GameVersion v = VANILLA.get(id);
        if (v == null) {
            v = new GameVersion(id, "Vanilla", "vanilla", 0, null, null, "Minecraft " + id,
                    "Plain Minecraft " + id + ", as Mojang ships it. No Solar mods for this version.", "");
            VANILLA.put(id, v);
        }
        return v;
    }

    /** Fabric Loader on a version without a Solar build (Fabric supports 1.14 and newer). */
    boolean plainFabric;
    private static final java.util.Map<String, GameVersion> FABRIC = new java.util.HashMap<String, GameVersion>();

    static synchronized GameVersion fabricOf(String id) {
        GameVersion v = FABRIC.get(id);
        if (v == null) {
            v = new GameVersion(id, "Fabric", "fabric", 0, null, null, "Minecraft " + id + " · Fabric",
                    "Minecraft " + id + " with Fabric Loader, for Fabric mods. No Solar mods for this version.", "");
            v.plainFabric = true;
            FABRIC.put(id, v);
        }
        return v;
    }

    /** Fabric Loader exists for 1.14 and every newer release. */
    static boolean fabricSupported(String id) {
        if (id == null) return false;
        String[] p = id.split("\\.");
        if (!"1".equals(p[0])) return p[0].matches("\\d+");      // 26.x and later
        try { return p.length > 1 && Integer.parseInt(p[1]) >= 14; } catch (NumberFormatException e) { return false; }
    }

    /** No Solar build: plain vanilla or plain Fabric. */
    boolean plain() { return modResource == null; }

    /** A version with its own Solar build (Forge / Legacy Fabric 1.8.9, Fabric 1.21.11 and 26.4). */
    boolean solar() { return modResource != null; }

    /** Plain vanilla: no mod loader, no Solar. */
    boolean vanilla() { return modResource == null && !plainFabric; }

    /** Fabric or vanilla on the modern code path (true for every version but Forge 1.8.9). */
    boolean modern() { return this != LEGACY && this != LEGACY_FABRIC; }

    /** Fabric with Solar (1.21.11 / 26.4 and the FAMILIES versions). */
    boolean fabric() { return this == MODERN || this == LATEST || familyBuild; }

    /** "Fabric 1.21.11" / "Forge 1.8.9". */
    String label() { return loader + " " + id; }

    /** What a new instance of this version runs on: Legacy Fabric on 1.8.9, Fabric wherever it exists. */
    GameVersion byDefault() { return plain() && fabricSupported(id) ? fabricOf(id) : this; }

    String defaultLoader() { return this == LEGACY ? LEGACY_FABRIC.loader : byDefault().loader; }

    /** A known Solar version, else a vanilla one; no id (old instances) means 1.8.9. */
    static GameVersion of(String id) {
        if (id == null || id.trim().isEmpty()) return LEGACY;
        for (GameVersion v : ALL) if (v.id.equals(id)) return v;
        GameVersion f = family(id);
        return f != null ? f : vanilla(id);
    }

    /** Mojang's release ids, newest first, once loadReleases() has run (empty while offline). */
    private static volatile java.util.List<String> releases = new java.util.ArrayList<String>();

    /** Fetches Mojang's version manifest in the background: the version picker offers every release. */
    static void loadReleases() {
        Thread t = new Thread(new Runnable() {
            public void run() {
                try {
                    java.util.Map<String, Object> m = Json.obj(Json.parse(Http.getString("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json")));
                    java.util.List<String> out = new java.util.ArrayList<String>();
                    for (Object o : Json.arr(m.get("versions"))) {
                        java.util.Map<String, Object> e = Json.obj(o);
                        if (!"release".equals(Json.str(e.get("type")))) continue;
                        String id = Json.str(e.get("id"));
                        out.add(id);
                    }
                    releases = out;
                } catch (Exception ignored) {
                    // offline: the picker shows the Solar versions only
                }
            }
        }, "mc-versions");
        t.setDaemon(true);
        t.start();
    }

    /** Every version the picker offers. */
    static java.util.List<GameVersion> everything() {
        java.util.List<GameVersion> out = new ArrayList<GameVersion>(Arrays.asList(main()));
        for (GameVersion v : ALL) if (!out.contains(v)) out.add(v);
        for (String id : releases) {
            GameVersion v = of(id);
            if (!out.contains(v)) out.add(v);
        }
        return out;
    }

    /**
     * The three versions on Home, Instances and the pickers. Settings.mainVersions can swap any of them for another
     * version; "latest" (the last slot by default, 1.8.9 the first) always means the newest Sun Client version, so a launcher update
     * that brings a new Minecraft moves it along by itself.
     */
    private static volatile String[] slots = {LEGACY.id, MODERN.id, "latest"};

    static void setMain(String csv) {
        String[] def = {LEGACY.id, MODERN.id, "latest"};
        // the old order (newest first) as it was saved: oldest on the left from now on
        if (csv != null && csv.replace(" ", "").equals("latest," + MODERN.id + "," + LEGACY.id)) csv = "";
        String[] parts = csv == null || csv.trim().isEmpty() ? new String[0] : csv.split(",");
        for (int i = 0; i < def.length && i < parts.length; i++) if (!parts[i].trim().isEmpty()) def[i] = parts[i].trim();
        slots = def;
    }

    static String mainCsv() { return String.join(",", slots); }

    static GameVersion[] main() {
        String[] s = slots;
        java.util.List<GameVersion> out = new ArrayList<GameVersion>();
        for (String id : s) {
            GameVersion v = "latest".equals(id) ? LATEST : of(id);
            if (!out.contains(v)) out.add(v);
        }
        for (GameVersion v : ALL) if (out.size() < 3 && !out.contains(v)) out.add(v);
        return out.toArray(new GameVersion[0]);
    }

    /** Puts v in slot i (the newest Sun Client version is stored as "latest" so it keeps following new releases). */
    static void setSlot(int i, GameVersion v) {
        String[] s = slots.clone();
        if (i < 0 || i >= s.length) return;
        s[i] = v == LATEST ? "latest" : v.id;
        slots = s;
    }

    @Override public String toString() { return id; }
}
