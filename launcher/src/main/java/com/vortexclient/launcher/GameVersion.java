package com.vortexclient.launcher;

/**
 * The Minecraft versions Sun Client runs. Each one has its own mod loader, Java, bundled Sun Client mod,
 * default instance template and content filters (Modrinth / CurseForge).
 */
final class GameVersion {
    /** 1.8.9 Forge: the classic PvP version (OptiFine, Forge mods, Java 8). */
    static final GameVersion LEGACY = new GameVersion("1.8.9", "Forge", "forge", 8, "sun-client.jar", "maxfps",
            "Legacy PvP", "1.8.9 combat. OptiFine, Forge mods and the Solar lobby.", "11.15.1.2318");
    /** 1.21.11 Fabric: modern PvP (mace, spear, sword, axe, crystal) with Sodium, Iris and friends (Java 21). */
    static final GameVersion MODERN = new GameVersion("1.21.11", "Fabric", "fabric", 21, "sun-client-modern.jar", "maxfps-1.21.11",
            "Modern PvP", "1.21.11 combat. Sodium, Iris shaders, mace, sword and axe kits.", "0.20.1");

    /** 26.3 Fabric: the newest Minecraft (Java 25, SDL3 window), same Sun Client as 1.21.11. */
    static final GameVersion LATEST = new GameVersion("26.3", "Fabric", "fabric", 25, "sun-client-26.jar", "maxfps-26.3",
            "Latest PvP", "26.3, the newest Minecraft. Sodium, Iris shaders, every kit.", "0.20.1");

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

    boolean modern() { return this != LEGACY; }

    /** "Fabric 1.21.11" / "Forge 1.8.9". */
    String label() { return loader + " " + id; }

    static GameVersion of(String id) {
        if (id != null) for (GameVersion v : ALL) if (v.id.equals(id)) return v;
        return LEGACY;
    }

    @Override public String toString() { return id; }
}
