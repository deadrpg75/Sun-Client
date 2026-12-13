package com.sunclient.launcher;

import java.io.File;
import java.io.IOException;
import java.util.zip.ZipFile;

/**
 * 1.8.9 instances can switch between Forge and Legacy Fabric. Mods made for the other loader are set aside as
 * "<name>.jar.forge" / "<name>.jar.fabric" (the loaders don't load them, the Mods tab doesn't list them) and come back
 * when the instance switches back. OptiFine runs on both; on Legacy Fabric it needs OptiFabric, which is installed
 * here (a pinned, tested Modrinth version) the first time it is needed.
 */
final class LoaderMods {
    /** OptiFabric for Legacy Fabric 1.8.9 (Modrinth project FCvC00y3), 2.3.6+1.3.1. */
    static final String OPTIFABRIC_PROJECT = "FCvC00y3", OPTIFABRIC_VERSION = "VxbRKwpM";
    private static final String FORGE = ".forge", FABRIC = ".fabric";

    private LoaderMods() {}

    /** Renames only: safe on the UI thread's helper threads, no network. */
    static void sort(Instance in, Installer.Log log) {
        if (in.modern()) return;
        File[] files = in.mods().listFiles();
        if (files == null) return;
        boolean fabric = in.legacyFabric();
        for (File f : files) {
            String n = f.getName();
            if (n.equals("sun-client.jar") || n.toLowerCase(java.util.Locale.ROOT).contains("optifine")) continue;
            String back = fabric ? FABRIC : FORGE;             // set aside earlier for this loader: bring it back
            if (n.endsWith(".jar" + back)) {
                rename(f, n.substring(0, n.length() - back.length()), log);
                continue;
            }
            if (!n.endsWith(".jar")) continue;
            String kind = kind(f);
            if (fabric && "forge".equals(kind)) rename(f, n + FORGE, log);
            else if (!fabric && "fabric".equals(kind)) rename(f, n + FABRIC, log);
        }
    }

    /** Before a 1.8.9 launch: sort, then OptiFabric on Legacy Fabric when OptiFine is there. */
    static void prepare(Instance in, Installer.Log log) {
        sort(in, log);
        if (!in.legacyFabric() || !hasEnabledOptifine(in) || hasOptifabric(in)) return;
        try {
            log.line("OptiFine on Legacy Fabric needs OptiFabric; installing it…");
            Modrinth.install(Modrinth.project(OPTIFABRIC_PROJECT), in, log, OPTIFABRIC_VERSION);
        } catch (IOException e) {
            log.line("Couldn't install OptiFabric (" + e.getMessage() + "); the game starts without OptiFine.");
        }
    }

    /** "fabric", "forge" or null (unknown: left alone). */
    static String kind(File jar) {
        ZipFile z = null;
        try {
            z = new ZipFile(jar);
            if (z.getEntry("fabric.mod.json") != null) return "fabric";
            if (z.getEntry("mcmod.info") != null || z.getEntry("META-INF/mods.toml") != null
                    || z.getEntry("META-INF/fml_cache_annotation.json") != null) return "forge";
            java.util.zip.ZipEntry m = z.getEntry("META-INF/MANIFEST.MF");   // coremods / Mixin tweaker mods
            if (m != null) {
                java.io.InputStream ms = z.getInputStream(m);
                try {
                    java.util.jar.Attributes a = new java.util.jar.Manifest(ms).getMainAttributes();
                    if (a.getValue("TweakClass") != null || a.getValue("FMLCorePlugin") != null
                            || a.getValue("ForceLoadAsMod") != null) return "forge";
                } finally { ms.close(); }
            }
            return null;
        } catch (IOException e) {
            return null;
        } finally {
            if (z != null) try { z.close(); } catch (IOException ignored) {}
        }
    }

    private static boolean hasEnabledOptifine(Instance in) {
        File[] files = in.mods().listFiles();
        if (files != null) for (File f : files) {
            String n = f.getName().toLowerCase(java.util.Locale.ROOT);
            if (n.contains("optifine") && n.endsWith(".jar")) return true;
        }
        return false;
    }

    private static boolean hasOptifabric(Instance in) {
        File[] files = in.mods().listFiles();
        if (files != null) for (File f : files) {
            String n = f.getName().toLowerCase(java.util.Locale.ROOT);
            if (n.startsWith("optifabric") && (n.endsWith(".jar") || n.endsWith(".jar.disabled"))) return true;
        }
        return false;
    }

    private static void rename(File f, String to, Installer.Log log) {
        File t = new File(f.getParentFile(), to);
        if (t.exists()) return;
        if (f.renameTo(t)) log.line((to.endsWith(FORGE) || to.endsWith(FABRIC) ? "Set aside " + f.getName() + " (made for the other loader)"
                : "Back in: " + to));
    }
}
