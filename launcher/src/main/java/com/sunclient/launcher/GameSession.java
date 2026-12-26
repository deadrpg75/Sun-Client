package com.sunclient.launcher;

import java.io.*;
import java.util.Properties;

/**
 * The game that was started last, written down in the data folder. Closing the launcher really quits it, also while
 * you play; the next start reads this note to know whether that game is still open, and does what was left to do.
 */
final class GameSession {
    private GameSession() {}

    private static File file(Paths paths) { return new File(paths.base, "game-session.properties"); }

    static void began(Paths paths, Instance in, Process game) {
        try {
            long pid = (Long) Process.class.getMethod("pid").invoke(game);
            Properties p = new Properties();
            p.setProperty("instance", in.id);
            p.setProperty("pid", String.valueOf(pid));
            p.setProperty("started", started(pid));
            OutputStream out = new FileOutputStream(file(paths));
            try { p.store(out, null); } finally { out.close(); }
        } catch (Exception ignored) {}              // Java 8: no process ids, as before
    }

    static void ended(Paths paths) { file(paths).delete(); }

    /** When that process started ("" = it's gone); a later process can get the same id. */
    private static String started(long pid) throws Exception {
        Class<?> ph = Class.forName("java.lang.ProcessHandle");
        Object h = ((java.util.Optional<?>) ph.getMethod("of", long.class).invoke(null, pid)).orElse(null);
        if (h == null || !(Boolean) ph.getMethod("isAlive").invoke(h)) return "";
        Object info = ph.getMethod("info").invoke(h);
        Object at = ((java.util.Optional<?>) Class.forName("java.lang.ProcessHandle$Info").getMethod("startInstant").invoke(info)).orElse(null);
        return at == null ? "unknown" : at.toString();
    }

    private static Properties read(Paths paths) {
        File f = file(paths);
        if (!f.isFile()) return null;
        Properties p = new Properties();
        try {
            InputStream in = new FileInputStream(f);
            try { p.load(in); } finally { in.close(); }
            return p;
        } catch (IOException e) { return null; }
    }

    /** A game started by a launcher that was closed since is still open. */
    static boolean open(Paths paths) {
        Properties p = read(paths);
        if (p == null) return false;
        try {
            String now = started(Long.parseLong(p.getProperty("pid", "-1")));
            return !now.isEmpty() && now.equals(p.getProperty("started"));
        } catch (Exception e) { return false; }
    }

    /** That game was closed while no launcher was open: its settings still have to reach the other instances. */
    static void finish(Paths paths, Settings s, Instances instances, Installer.Log log) {
        Properties p = read(paths);
        if (p == null || open(paths)) return;
        ended(paths);
        Restart.take(paths);                        // a restart asked for back then would only surprise now
        Instance in = instances.get(p.getProperty("instance", ""));
        if (in == null || !s.syncSettings || in.ownSettings) return;
        try { SettingsSync.push(paths, in); } catch (Exception e) { log.line("Couldn't take over the settings of " + in.name + ": " + e); }
    }
}
