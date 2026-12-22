package com.sunclient.launcher;

import java.io.File;

/**
 * Folder layout. macOS: ~/Library/Application Support/SunClient, Windows: %APPDATA%\\SunClient, Linux: ~/.sunclient
 *   libraries/ versions/ assets/ natives/ natives-arm64/   shared by every instance
 *   instances/&lt;id&gt;/                                    one game folder per instance
 *   cache/                                               Modrinth icons and modpack files
 */
final class Paths {
    final File base, libraries, versions, assets, natives, nativesArm64, instances, cache, runtimes;
    private final File legacyBase;

    /** A known data folder (the running game tells us its own). */
    Paths(File data) {
        base = data;
        legacyBase = new File(data, ".none");
        libraries = new File(base, "libraries");
        versions = new File(base, "versions");
        assets = new File(base, "assets");
        natives = new File(base, "natives");
        nativesArm64 = new File(base, "natives-arm64");
        instances = new File(base, "instances");
        cache = new File(base, "cache");
        runtimes = new File(base, "runtimes");
    }

    Paths() {
        String home = System.getProperty("user.home");
        File sun, old;
        if (Platform.isMac()) {
            sun = new File(home, "Library/Application Support/SunClient");
            old = new File(home, "Library/Application Support/VortexClient");
        } else if (Platform.isWindows()) {
            File roaming = windowsRoaming(home);
            sun = new File(roaming, "SunClient");
            old = new File(roaming, "VortexClient");
        } else {
            sun = new File(home, ".sunclient");
            old = new File(home, ".vortexclient");
        }
        // Sun Client (v0.4) was Vortex Client: move the old data folder over once; if that fails (e.g. the game is open), keep using it
        if (!sun.exists() && old.isDirectory() && !old.renameTo(sun)) sun = old;
        base = sun;
        legacyBase = Platform.isMac() ? new File(home, "Library/Application Support/VertexClient")
                : Platform.isWindows() ? new File(windowsRoaming(home), "VertexClient")
                : new File(home, ".vertexclient");
        libraries = new File(base, "libraries");
        versions = new File(base, "versions");
        assets = new File(base, "assets");
        natives = new File(base, "natives");
        nativesArm64 = new File(base, "natives-arm64");
        instances = new File(base, "instances");
        cache = new File(base, "cache");
        runtimes = new File(base, "runtimes");
    }

    /** Creates the folders, first moving the data of the old "Vertex" launcher (v0.2) over if there is any. */
    void create() {
        if (!base.exists() && legacyBase.isDirectory()) legacyBase.renameTo(base);
        for (File f : new File[]{base, libraries, versions, assets, natives, nativesArm64, instances, cache, runtimes}) f.mkdirs();
    }

    /** %APPDATA% (where .minecraft lives too); follows user.home when that was overridden (tests use a fake home). */
    private static File windowsRoaming(String home) {
        String appdata = System.getenv("APPDATA");
        File def = new File(home, "AppData\\Roaming");
        boolean overridden = !home.equals(System.getenv("USERPROFILE"));
        if (appdata != null && !appdata.isEmpty() && !overridden) return new File(appdata);
        return def;
    }

    File clientJar() { return new File(versions, Installer.MC_VERSION + "/" + Installer.MC_VERSION + ".jar"); }

    /** The pre-instances single game folder, migrated into the first instance. */
    File legacyGame() { return new File(base, "game"); }
}
