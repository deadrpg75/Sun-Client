package com.vortexclient.launcher;

import java.io.File;

/**
 * Folder layout. On macOS: ~/Library/Application Support/VortexClient
 *   libraries/ versions/ assets/ natives/ natives-arm64/   shared by every instance
 *   instances/&lt;id&gt;/                                    one game folder per instance
 *   cache/                                               Modrinth icons and modpack files
 */
final class Paths {
    final File base, libraries, versions, assets, natives, nativesArm64, instances, cache, runtimes;
    private final File legacyBase;

    Paths() {
        String home = System.getProperty("user.home");
        File sun = Platform.isMac() ? new File(home, "Library/Application Support/SunClient") : new File(home, ".sunclient");
        File vortex = Platform.isMac() ? new File(home, "Library/Application Support/VortexClient") : new File(home, ".vortexclient");
        // Sun Client (v0.4) was Vortex: move the old data folder over once; if that fails (e.g. the game is open), keep using it
        if (!sun.exists() && vortex.isDirectory() && !vortex.renameTo(sun)) sun = vortex;
        base = sun;
        legacyBase = Platform.isMac()
                ? new File(home, "Library/Application Support/VertexClient")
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

    File clientJar() { return new File(versions, Installer.MC_VERSION + "/" + Installer.MC_VERSION + ".jar"); }

    /** The pre-instances single game folder, migrated into the first instance. */
    File legacyGame() { return new File(base, "game"); }
}
