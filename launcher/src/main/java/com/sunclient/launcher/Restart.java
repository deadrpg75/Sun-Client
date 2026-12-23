package com.sunclient.launcher;

import java.io.*;
import java.util.Properties;

/** "Restart" in the game's Browse page: the game leaves this note and closes, the launcher starts it again where you were. */
final class Restart {
    String instance, server, world;

    private static File file(Paths paths) { return new File(paths.base, "restart.properties"); }

    static void ask(Paths paths, String instance, String server, String world) throws IOException {
        Properties p = new Properties();
        p.setProperty("instance", instance);
        if (server != null) p.setProperty("server", server);
        if (world != null) p.setProperty("world", world);
        OutputStream out = new FileOutputStream(file(paths));
        try { p.store(out, null); } finally { out.close(); }
    }

    /** The note, once; null when the game was simply closed. */
    static Restart take(Paths paths) {
        File f = file(paths);
        if (!f.isFile()) return null;
        try {
            Properties p = new Properties();
            InputStream in = new FileInputStream(f);
            try { p.load(in); } finally { in.close(); }
            Restart r = new Restart();
            r.instance = p.getProperty("instance"); r.server = p.getProperty("server"); r.world = p.getProperty("world");
            return r.instance == null ? null : r;
        } catch (IOException e) {
            return null;
        } finally { f.delete(); }
    }
}
