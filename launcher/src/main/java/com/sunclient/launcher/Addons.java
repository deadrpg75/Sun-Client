package com.sunclient.launcher;

import java.io.*;

/** The Sun mod bundled in the launcher jar, plus OptiFine detection. */
final class Addons {
    /** The bundled Sun Client mod, as packed in the launcher jar and copied into mods/. */
    static final String MOD_FILE = "sun-client.jar";

    /** Performance mods recommended for 1.8.9 PvP (Modrinth slugs). */
    static final String[] RECOMMENDED = {"entityculling", "phosphorlegacyforge"};

    static final String OPTIFINE_URL = "https://optifine.net/downloads";
    /** The OptiFine build for Forge 1.8.9 PvP. OptiFine can't be redistributed, so the user downloads it from optifine.net. */
    static final String OPTIFINE_FILE = "OptiFine_1.8.9_HD_U_M5.jar";
    static final String OPTIFINE_PAGE = "https://optifine.net/adloadx?f=" + OPTIFINE_FILE;

    private Addons() {}

    /** Any jar in the folder whose name contains "optifine" (enabled or not). */
    static File optifine(File modsDir) {
        File[] files = modsDir.listFiles();
        if (files != null) for (File f : files) {
            String n = f.getName().toLowerCase();
            if (n.contains("optifine") && (n.endsWith(".jar") || n.endsWith(".jar.disabled"))) return f;
        }
        return null;
    }

    /** Iris (shaders on 1.21.11) in the folder, enabled or not, or null. */
    static File iris(File modsDir) {
        File[] files = modsDir.listFiles();
        if (files != null) for (File f : files) {
            String n = f.getName().toLowerCase();
            if (n.startsWith("iris") && (n.endsWith(".jar") || n.endsWith(".jar.disabled"))) return f;
        }
        return null;
    }

    /** The newest finished OptiFine 1.8.9 jar in ~/Downloads, or null. */
    static File downloadedOptifine() {
        File[] files = Platform.downloadsDir().listFiles();
        File best = null;
        if (files != null) for (File f : files) {
            String n = f.getName().toLowerCase();
            if (n.startsWith("optifine_1.8.9") && n.endsWith(".jar") && f.length() > 100_000
                    && (best == null || f.lastModified() > best.lastModified())) best = f;
        }
        return best;
    }

    /** Copies an OptiFine jar into the instance's mods/, replacing any other OptiFine there. */
    static File installOptifine(Instance instance, File jar) throws IOException {
        File mods = instance.mods();
        mods.mkdirs();
        File old = optifine(mods);
        File target = new File(mods, jar.getName());
        copy(jar, target);
        if (old != null && !old.equals(target)) old.delete();
        return target;
    }

    private static void copy(File from, File to) throws IOException {
        File tmp = new File(to.getPath() + ".part");
        InputStream in = new FileInputStream(from);
        try {
            OutputStream out = new FileOutputStream(tmp);
            try {
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            } finally { out.close(); }
        } finally { in.close(); }
        if (to.exists() && !to.delete()) throw new IOException("Could not replace " + to);
        if (!tmp.renameTo(to)) throw new IOException("Could not write " + to);
    }

    /**
     * Copies the Sun mod packed inside the launcher jar into the instance's mods/ (or removes it when
     * the instance has it switched off), and cleans up jars left by older builds.
     */
    static void installBundledMod(Paths paths, Instance instance, Installer.Log log) throws IOException {
        File mods = instance.mods();
        mods.mkdirs();
        File target = new File(mods, MOD_FILE);
        File[] old = mods.listFiles();
        if (old != null) for (File f : old) {
            String n = f.getName();
            // older names of this mod (Vertex, Sun): a second copy would load the mod twice
            if ((n.matches("vertex-.*\\.jar") || n.matches("vortex-.*\\.jar")) && !n.equals(MOD_FILE)) f.delete();
        }
        if (!instance.includeSun) {
            if (target.delete()) log.line("Sun Client mod switched off for " + instance.name + ".");
            return;
        }
        // the version's Solar build, downloaded from GitHub and SHA-256 checked (SolarJars); none for vanilla versions
        File solar;
        try {
            solar = SolarJars.get(paths, instance, log);
        } catch (SolarJars.NotOut e) {
            // no release carries this version's build yet: the game still starts (with the one it has, or without)
            log.line(target.isFile() ? "No newer Sun Client mod for Minecraft " + instance.version + "; keeping the one that's installed."
                    : "Sun Client's features for Minecraft " + instance.version + " aren't out yet; it starts without them.");
            return;
        }
        if (solar == null) {
            if (target.delete()) log.line("Minecraft " + instance.version + " has no Solar build; playing vanilla.");
            return;
        }
        InputStream in = new FileInputStream(solar);
        File tmp = new File(mods, MOD_FILE + ".part");
        try (OutputStream out = new FileOutputStream(tmp)) { Http.copy(in, out); } finally { in.close(); }
        if (target.isFile() && Http.sha1(target).equals(Http.sha1(tmp))) {
            tmp.delete();
        } else {
            target.delete();
            if (!tmp.renameTo(target)) throw new IOException("Could not write " + target);
            log.line("Installed the Sun Client mod into " + instance.name + ".");
        }
    }
}
