package com.sunclient.launcher;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.*;

/**
 * Versions up to 0.7.3 made the 1.8.9 Max FPS instance with someone else's keys (hotbar 5-9 on F, G, Z, X and Mouse 4,
 * drop on 5, perspective on R). New instances no longer get them; people who already did are asked once.
 */
final class KeyReset {
    private KeyReset() {}

    private static final String[] SHIPPED = {"key_key.hotbar.5:33", "key_key.hotbar.6:34", "key_key.hotbar.7:44",
            "key_key.hotbar.8:45", "key_key.hotbar.9:-97", "key_key.togglePerspective:19", "key_key.drop:6"};

    /** Every 1.8.9 options.txt (the shared copy too) that still has exactly those keys. */
    static List<File> affected(Paths paths, Instances instances) {
        List<File> out = new ArrayList<File>();
        List<File> all = new ArrayList<File>();
        all.add(new File(SettingsSync.dir(paths), "options.txt"));
        for (Instance in : instances.all()) if (in.version.equals(GameVersion.LEGACY.id)) all.add(new File(in.dir, "options.txt"));
        for (File f : all) {
            try { if (f.isFile() && read(f).containsAll(Arrays.asList(SHIPPED))) out.add(f); } catch (IOException ignored) {}
        }
        return out;
    }

    /** Takes the keys out, so Minecraft uses its own defaults; the old file stays next to it as options.txt.keys-backup. */
    static void reset(List<File> files) throws IOException {
        for (File f : files) {
            File backup = new File(f.getPath() + ".keys-backup");
            if (!backup.exists()) Files.copy(f.toPath(), backup.toPath());
            StringBuilder sb = new StringBuilder();
            for (String l : read(f)) if (!l.startsWith("key_")) sb.append(l).append('\n');
            Files.write(f.toPath(), sb.toString().getBytes(Charset.forName("UTF-8")));
        }
    }

    private static List<String> read(File f) throws IOException {
        return Files.readAllLines(f.toPath(), Charset.forName("UTF-8"));
    }
}
