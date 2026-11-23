package com.vortexclient.launcher;

import java.io.*;

/** The Vortex mod bundled in the launcher jar, plus OptiFine detection. */
final class Addons {
    /** Performance mods recommended for 1.8.9 PvP (Modrinth slugs). */
    static final String[] RECOMMENDED = {"entityculling", "phosphorlegacyforge", "patcher"};

    static final String OPTIFINE_URL = "https://optifine.net/downloads";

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

    /**
     * Copies the Vortex mod packed inside the launcher jar into the instance's mods/ (or removes it when
     * the instance has it switched off), and cleans up jars left by older builds.
     */
    static void installBundledMod(Instance instance, Installer.Log log) throws IOException {
        File mods = instance.mods();
        mods.mkdirs();
        File target = new File(mods, "vortex-mod.jar");
        File[] old = mods.listFiles();
        if (old != null) for (File f : old) {
            String n = f.getName();
            if ((n.matches("vertex-.*\\.jar") || n.matches("vortex-.*\\.jar")) && !n.equals("vortex-mod.jar")) f.delete();
        }
        if (!instance.includeVortex) {
            if (target.delete()) log.line("Vortex mod switched off for " + instance.name + ".");
            return;
        }
        InputStream in = Addons.class.getResourceAsStream("/vortex-mod.jar");
        if (in == null) {
            log.line("Launcher was built without a bundled mod; using whatever is in the mods folder.");
            return;
        }
        File tmp = new File(mods, "vortex-mod.jar.part");
        try (OutputStream out = new FileOutputStream(tmp)) { Http.copy(in, out); } finally { in.close(); }
        if (target.isFile() && Http.sha1(target).equals(Http.sha1(tmp))) {
            tmp.delete();
        } else {
            target.delete();
            if (!tmp.renameTo(target)) throw new IOException("Could not write " + target);
            log.line("Installed Vortex mod into " + instance.name + ".");
        }
    }
}
