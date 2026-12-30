package com.sunclient.launcher;

import java.io.*;

/**
 * Keeps video, OptiFine and Sun settings the same in every instance (launcher setting "Sync settings
 * between instances", on by default). The shared copy lives in shared-settings/ next to instances/: Play
 * copies it into the instance, and when the game closes the instance's (possibly changed) files go back.
 * Worlds, mods, resource packs, servers and HUD-unrelated files stay per instance.
 */
final class SettingsSync {
    static final String[] FILES = {"options.txt", "optionsof.txt", "config/sun.json", "config/sun-client.json"};
    /** 1.21.11: vanilla options, Sun Client and the performance mods' settings. */
    static final String[] MODERN_FILES = {"options.txt", "config/sunclient.json", "config/sodium-options.json",
            "config/sodium-extra-options.json", "config/iris.properties", "config/dynamic_fps.json"};

    static String[] files(Instance in) { return in.modern() ? MODERN_FILES : FILES; }

    private SettingsSync() {}

    static File dir(Paths paths) { return new File(paths.base, "shared-settings"); }
    /** Each Minecraft version has its own shared copy (their options.txt files aren't compatible). */
    /** With "Separate settings for each account" on: the account playing now, whose shared copy is used. */
    static volatile String account;

    static File dir(Paths paths, Instance in) {
        File d = in.modern() ? new File(paths.base, "shared-settings-" + in.version) : dir(paths);
        return account == null ? d : new File(d, "accounts/" + account);
    }

    /**
     * Before v0.6 the 1.8.9 client saved config/vortex.json, config/vortex-client.json and config/vortex/: rename them
     * to the Sun names once (never over a newer file).
     */
    static void migrateOldNames(File dir) {
        String[][] moves = {{"config/vortex.json", "config/sun.json"}, {"config/vortex-client.json", "config/sun-client.json"},
                {"config/vortex", "config/sun"}};
        for (String[] m : moves) {
            File a = new File(dir, m[0]), b = new File(dir, m[1]);
            if (a.exists() && !b.exists()) a.renameTo(b);
        }
    }

    /** Before launch: shared copy -> instance (only files that exist in the shared copy). */
    static void pull(Paths paths, Instance in, Installer.Log log) {
        migrateOldNames(dir(paths));
        migrateOldNames(in.dir);
        int n = 0;
        for (String rel : files(in)) {
            File from = new File(dir(paths, in), rel);
            if (from.isFile() && copy(from, new File(in.dir, rel))) n++;
        }
        if (n > 0) log.line("Synced settings into " + in.name + " (" + n + " files)");
    }

    /** The instance's settings files as they are now (for test runs that must leave them unchanged). */
    static java.util.Map<String, byte[]> snapshot(Instance in) {
        java.util.Map<String, byte[]> out = new java.util.LinkedHashMap<String, byte[]>();
        for (String rel : files(in)) {
            File f = new File(in.dir, rel);
            if (!f.isFile()) continue;
            try { out.put(rel, java.nio.file.Files.readAllBytes(f.toPath())); } catch (Exception ignored) {}
        }
        return out;
    }

    /** Puts back what {@link #snapshot} saw. */
    static void restore(Instance in, java.util.Map<String, byte[]> snap) {
        for (java.util.Map.Entry<String, byte[]> e : snap.entrySet()) {
            try { java.nio.file.Files.write(new File(in.dir, e.getKey()).toPath(), e.getValue()); } catch (Exception ignored) {}
        }
    }

    /** After the game closes: instance -> shared copy. */
    static void push(Paths paths, Instance in) {
        for (String rel : files(in)) {
            File from = new File(in.dir, rel);
            if (from.isFile()) copy(from, new File(dir(paths, in), rel));
        }
    }

    /**
     * Copies Minecraft settings (options.txt: video, controls, key binds, sound) plus Solar and mod settings from one
     * instance to another of the same version. With sync on, the shared copy is updated too (it's what Play uses).
     */
    static int copySettings(Paths paths, Settings s, Instance from, Instance to) {
        int n = 0;
        if (from == to || !from.version.equals(to.version)) return 0;
        for (String rel : files(from)) {
            File f = new File(from.dir, rel);
            if (!f.isFile()) continue;
            if (copy(f, new File(to.dir, rel))) n++;
            if (s.syncSettings && !to.ownSettings) copy(f, new File(dir(paths, to), rel));
        }
        return n;
    }

    /** Minecraft options and mod settings for a copy on another modern version. It keeps them as its own. */
    static void carry(Instance from, Instance to) {
        copy(new File(from.dir, "options.txt"), new File(to.dir, "options.txt"));
        tree(new File(from.dir, "config"), new File(to.dir, "config"));
        to.ownSettings = true;
        to.save();
    }

    private static void tree(File from, File to) {
        File[] fs = from.listFiles();
        if (fs != null) for (File f : fs) if (f.isDirectory()) tree(f, new File(to, f.getName())); else copy(f, new File(to, f.getName()));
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
