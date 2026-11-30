package com.vortexclient.launcher;

import java.io.*;

/**
 * Keeps video, OptiFine and Vortex settings the same in every instance (launcher setting "Sync settings
 * between instances", on by default). The shared copy lives in shared-settings/ next to instances/: Play
 * copies it into the instance, and when the game closes the instance's (possibly changed) files go back.
 * Worlds, mods, resource packs, servers and HUD-unrelated files stay per instance.
 */
final class SettingsSync {
    static final String[] FILES = {"options.txt", "optionsof.txt", "config/vortex.json", "config/vortex-client.json"};
    /** 1.21.11: vanilla options, Sun Client and the performance mods' settings. */
    static final String[] MODERN_FILES = {"options.txt", "config/sunclient.json", "config/sodium-options.json",
            "config/sodium-extra-options.json", "config/iris.properties", "config/dynamic_fps.json"};

    static String[] files(Instance in) { return in.modern() ? MODERN_FILES : FILES; }

    private SettingsSync() {}

    static File dir(Paths paths) { return new File(paths.base, "shared-settings"); }
    /** Each Minecraft version has its own shared copy (their options.txt files aren't compatible). */
    static File dir(Paths paths, Instance in) { return in.modern() ? new File(paths.base, "shared-settings-" + in.version) : dir(paths); }

    /** Before launch: shared copy -> instance (only files that exist in the shared copy). */
    static void pull(Paths paths, Instance in, Installer.Log log) {
        int n = 0;
        for (String rel : files(in)) {
            File from = new File(dir(paths, in), rel);
            if (from.isFile() && copy(from, new File(in.dir, rel))) n++;
        }
        if (n > 0) log.line("Synced settings into " + in.name + " (" + n + " files)");
    }

    /** After the game closes: instance -> shared copy. */
    static void push(Paths paths, Instance in) {
        for (String rel : files(in)) {
            File from = new File(in.dir, rel);
            if (from.isFile()) copy(from, new File(dir(paths, in), rel));
        }
    }

    private static boolean copy(File from, File to) {
        try {
            to.getParentFile().mkdirs();
            InputStream in = new FileInputStream(from);
            try {
                OutputStream out = new FileOutputStream(to);
                try { Http.copy(in, out); } finally { out.close(); }
            } finally { in.close(); }
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
