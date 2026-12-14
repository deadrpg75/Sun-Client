package com.sunclient.launcher;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/**
 * One file that carries an instance's whole setup from one computer to another: a .sunprofile zip holding
 * options.txt, OptiFine and Solar settings, the Solar mod presets (HUD positions included) and a profile.json
 * with the game version, loader and mod list. Worlds, accounts, stats, caches, screenshots, logs and waypoints
 * never go in. Mod jars don't either; the mod list is recorded so they can be installed again.
 *
 * Import only writes files from the same allow-list, checks every entry name (no absolute paths, no "..", no
 * links out of the instance), caps the total size, and refuses a profile for another Minecraft version.
 */
final class ProfileBundle {
    static final String EXT = "sunprofile";
    static final int FORMAT = 1;
    static final String MANIFEST = "profile.json";
    /** Solar mod presets (1.8.9 and 1.21.11 folders). Anything else under config/ stays out. */
    static final String[] PRESET_DIRS = {"config/sun/presets/", "config/sunclient/presets/"};
    private static final long MAX_TOTAL = 200L << 20;
    private static final long MAX_ENTRY = 50L << 20;

    static final class Result {
        final int written, skipped;
        final String game, name;
        final List<String> mods;
        Result(int written, int skipped, String game, String name, List<String> mods) {
            this.written = written; this.skipped = skipped; this.game = game; this.name = name; this.mods = mods;
        }
    }

    private ProfileBundle() {}

    /** Files an instance exports: the same settings Play syncs, plus the preset folders. */
    static List<String> filesFor(Instance in) {
        List<String> out = new ArrayList<String>(Arrays.asList(SettingsSync.files(in)));
        for (String dir : PRESET_DIRS) {
            File d = new File(in.dir, dir);
            if (!d.isDirectory()) continue;
            walk(d, dir, out);
        }
        return out;
    }

    private static void walk(File dir, String prefix, List<String> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String rel = prefix + f.getName();
            if (f.isDirectory()) walk(f, rel + "/", out);
            else if (f.isFile()) out.add(rel);
        }
    }

    /** Writes the profile zip to {@code out}. Returns the number of settings files written. */
    static int export(Instance in, File out) throws IOException {
        List<String> mods = new ArrayList<String>();
        File[] jars = in.mods().listFiles();
        if (jars != null) for (File j : jars) if (j.isFile() && j.getName().endsWith(".jar")) mods.add(j.getName());
        Collections.sort(mods, String.CASE_INSENSITIVE_ORDER);

        Map<String, Object> manifest = new LinkedHashMap<String, Object>();
        manifest.put("format", FORMAT);
        manifest.put("app", "Sun Client");
        manifest.put("appVersion", LauncherWindow.VERSION);
        manifest.put("created", System.currentTimeMillis());
        manifest.put("name", in.name);
        manifest.put("game", in.version);
        manifest.put("loader", in.loader);
        manifest.put("mods", mods);

        int n = 0;
        ZipOutputStream zos = new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(out)));
        try {
            zos.putNextEntry(new ZipEntry(MANIFEST));
            zos.write(Json.write(manifest).getBytes("UTF-8"));
            zos.closeEntry();
            Set<String> seen = new HashSet<String>();
            for (String rel : filesFor(in)) {
                if (!seen.add(rel)) continue;
                File f = new File(in.dir, rel);
                if (!f.isFile() || !safe(rel)) continue;
                zos.putNextEntry(new ZipEntry(rel));
                InputStream is = new FileInputStream(f);
                try { Http.copy(is, zos); } finally { is.close(); }
                zos.closeEntry();
                n++;
            }
        } finally {
            zos.close();
        }
        return n;
    }

    /**
     * Writes the profile into {@code in}. When Sync settings is on, the shared copy is updated too, because Play copies
     * the shared copy over the instance and would otherwise undo the import.
     */
    static Result importInto(File zip, Instance in, Paths paths, Settings settings) throws IOException {
        Map<String, Object> manifest = readManifest(zip);
        String game = Json.str(manifest.get("game"));
        if (game == null || !game.equals(in.version))
            throw new IOException("This profile is for Minecraft " + game + ". This instance is " + in.version + ".");
        if (Json.arr(manifest.get("mods")) == null) throw new IOException("The profile has no mod list.");
        List<String> mods = new ArrayList<String>();
        for (Object o : Json.arr(manifest.get("mods"))) mods.add(String.valueOf(o));

        Set<String> allowed = new HashSet<String>(Arrays.asList(SettingsSync.files(in)));
        int written = 0, skipped = 0;
        long total = 0;
        List<String> done = new ArrayList<String>();
        ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)));
        try {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                String name = e.getName();
                if (e.isDirectory() || name.equals(MANIFEST)) continue;
                if (!safe(name) || !(allowed.contains(name) || underPresets(name))) { skipped++; continue; }
                File to = new File(in.dir, name);
                if (!inside(in.dir, to)) { skipped++; continue; }
                to.getParentFile().mkdirs();
                File tmp = new File(to.getParentFile(), to.getName() + ".part");
                long n = 0;
                OutputStream os = new FileOutputStream(tmp);
                try {
                    byte[] buf = new byte[65536];
                    int r;
                    while ((r = zis.read(buf)) > 0) {
                        n += r;
                        total += r;
                        if (n > MAX_ENTRY || total > MAX_TOTAL) throw new IOException("The profile is too large.");
                        os.write(buf, 0, r);
                    }
                } finally {
                    os.close();
                }
                if (to.exists() && !to.delete()) { tmp.delete(); throw new IOException("Could not replace " + name + "."); }
                if (!tmp.renameTo(to)) { tmp.delete(); throw new IOException("Could not write " + name + "."); }
                written++;
                done.add(name);
            }
        } finally {
            zis.close();
        }
        if (settings != null && settings.syncSettings && !in.ownSettings) {
            for (String rel : done) {
                if (!allowed.contains(rel) && !underPresets(rel)) continue;
                copy(new File(in.dir, rel), new File(SettingsSync.dir(paths, in), rel));
            }
        }
        return new Result(written, skipped, game, Json.str(manifest.get("name")), mods);
    }

    /** Reads profile.json without extracting anything. */
    static Map<String, Object> readManifest(File zip) throws IOException {
        ZipInputStream zis = new ZipInputStream(new BufferedInputStream(new FileInputStream(zip)));
        try {
            ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                if (!MANIFEST.equals(e.getName())) continue;
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int r;
                while ((r = zis.read(buf)) > 0) {
                    bo.write(buf, 0, r);
                    if (bo.size() > 1 << 20) throw new IOException("profile.json is too large.");
                }
                Map<String, Object> m = Json.obj(Json.parse(new String(bo.toByteArray(), "UTF-8")));
                if (m == null) throw new IOException("profile.json is not a profile.");
                Object f = m.get("format");
                if (!(f instanceof Number) || ((Number) f).intValue() != FORMAT)
                    throw new IOException("This profile needs a newer Sun Client (format " + f + ").");
                return m;
            }
        } catch (RuntimeException bad) {
            throw new IOException("This file is not a Sun Client profile.");
        } finally {
            zis.close();
        }
        throw new IOException("This file is not a Sun Client profile (no profile.json).");
    }

    private static boolean underPresets(String name) {
        for (String dir : PRESET_DIRS) if (name.startsWith(dir) && !name.endsWith("/")) return true;
        return false;
    }

    /** Relative, forward-slash names only, no parent segments, no drive letters, no backslashes. */
    static boolean safe(String name) {
        if (name == null || name.isEmpty() || name.startsWith("/") || name.contains("\\") || name.contains(":")) return false;
        for (String part : name.split("/")) if (part.isEmpty() || part.equals("..") || part.equals(".")) return false;
        return !name.contains("\0");
    }

    /** True when the file resolves inside the instance folder (guards against symlinks). */
    private static boolean inside(File root, File f) {
        try {
            String r = root.getCanonicalPath() + File.separator;
            File p = f.getParentFile();
            p.mkdirs();
            return (p.getCanonicalPath() + File.separator).startsWith(r);
        } catch (IOException e) {
            return false;
        }
    }

    private static void copy(File from, File to) {
        try {
            to.getParentFile().mkdirs();
            InputStream in = new FileInputStream(from);
            try {
                OutputStream out = new FileOutputStream(to);
                try { Http.copy(in, out); } finally { out.close(); }
            } finally { in.close(); }
        } catch (IOException ignored) {
        }
    }
}
