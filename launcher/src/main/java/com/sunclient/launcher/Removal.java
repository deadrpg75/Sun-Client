package com.sunclient.launcher;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/**
 * Taking mods, packs and maps out of an instance while its game runs. Everything ends up in the Trash. A running game keeps
 * reading its jars, so those only get a "<file>.trash" note, and the launcher moves them before the next start.
 */
final class Removal {
    private Removal() {}
    private static final String NOTE = ".trash", HELD = ".removed";
    private static final String[] FOLDERS = {"mods", "resourcepacks", "shaderpacks", "datapacks"};

    static boolean noted(File f) { return note(f).exists(); }
    private static File note(File f) { return new File(f.getPath() + NOTE); }
    static void keep(File f) { note(f).delete(); }

    static void later(File f) throws IOException { if (!note(f).exists() && !note(f).createNewFile()) throw new IOException("Couldn't mark " + f.getName()); }

    /** To the Trash; without one (Windows while a game runs) into a holding folder the launcher empties into it. */
    static void now(Instance in, File f) throws IOException {
        if (!f.exists()) return;
        try { Platform.moveToTrash(f); return; } catch (IOException ignored) {}
        File dir = new File(in.dir, HELD);
        dir.mkdirs();
        File to = new File(dir, f.getName());
        for (int n = 2; to.exists(); n++) to = new File(dir, n + " " + f.getName());
        if (!f.renameTo(to)) { if (f.isFile()) later(f); else throw new IOException(f.getName() + " is in use"); }
    }

    /** Before a start: what was removed while the game ran goes now. */
    static void finish(Instance in, Installer.Log log) {
        boolean changed = false;
        for (String folder : FOLDERS) {
            File[] fs = new File(in.dir, folder).listFiles();
            if (fs != null) for (File m : fs) {
                if (!m.getName().endsWith(NOTE) || !m.isFile()) continue;
                File f = new File(m.getPath().substring(0, m.getPath().length() - NOTE.length()));
                m.delete();
                if (!f.exists()) continue;
                try {
                    now(in, f);
                    log.line("Removed " + f.getName() + ".");
                    changed |= forget(in, f);
                } catch (IOException e) { log.line("Couldn't remove " + f.getName() + ": " + e.getMessage()); }
            }
        }
        File[] held = new File(in.dir, HELD).listFiles();
        if (held != null) for (File f : held) try { Platform.moveToTrash(f); } catch (IOException ignored) {}
        if (changed) in.save();
    }

    /** Drops the record of an installed file. */
    static boolean forget(Instance in, File f) {
        synchronized (in) {
            Instance.Content c = in.byFile(in.relative(f));
            return c != null && in.content.remove(c.projectId) != null;
        }
    }

    // ------------------------------------------------------------------ what a Fabric mod is and needs

    static final class Mod {
        String name, description, version;
        final Set<String> gives = new HashSet<String>(), needs = new HashSet<String>();
    }
    private static final Map<String, Mod> READ = new HashMap<String, Mod>();

    /** Name, ids and dependencies from fabric.mod.json; empty for other jars. */
    static synchronized Mod read(File jar) {
        String key = jar.getPath() + jar.lastModified();
        Mod m = READ.get(key);
        if (m != null) return m;
        m = new Mod();
        try (InputStream in = new FileInputStream(jar)) { read(in, m, 0); } catch (Exception ignored) {}
        READ.put(key, m);
        return m;
    }

    private static void read(InputStream raw, Mod m, int depth) throws IOException {
        ZipInputStream z = new ZipInputStream(new BufferedInputStream(raw));
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
            if (e.getName().equals("fabric.mod.json")) {
                Map<String, Object> j;
                // some mods break lines inside a text, which JSON doesn't allow
                try { j = Json.obj(Json.parse(new String(bytes(z), StandardCharsets.UTF_8).replace("\r", "").replace('\n', ' ').replace('\t', ' '))); } catch (RuntimeException bad) { continue; }
                m.gives.add(Json.str(j.get("id")));
                if (j.get("provides") instanceof List) for (Object o : Json.arr(j.get("provides"))) m.gives.add(Json.str(o));
                if (depth > 0) continue;
                m.name = Json.str(j.get("name"));
                if (m.name == null) m.name = Json.str(j.get("id"));
                m.description = Json.str(j.get("description"));
                m.version = Json.str(j.get("version"));
                if (j.get("depends") instanceof Map) m.needs.addAll(Json.obj(j.get("depends")).keySet());
            } else if (depth < 3 && e.getName().startsWith("META-INF/jars/") && e.getName().endsWith(".jar")) read(new ByteArrayInputStream(bytes(z)), m, depth + 1);
        }
    }

    private static byte[] bytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        return out.toByteArray();
    }

    /** The mods that can't load without this one, theirs included. Throws if Sun Client is among them. */
    static List<File> dependents(Instance in, File gone) throws IOException {
        List<File> out = new ArrayList<File>(), left = new ArrayList<File>();
        for (File f : in.modFiles()) if (!f.equals(gone) && !Instance.isDisabled(f) && !noted(f)) left.add(f);
        if (Instance.isDisabled(gone)) return out;
        File sun = new File(in.mods(), Addons.MOD_FILE);
        if (sun.isFile()) left.add(sun);
        Set<String> lost = new HashSet<String>(read(gone).gives);
        boolean optifine = pair(gone);
        for (boolean more = true; more; ) {
            more = false;
            Set<String> still = new HashSet<String>();
            for (File f : left) still.addAll(read(f).gives);
            for (Iterator<File> it = left.iterator(); it.hasNext(); ) {
                File f = it.next();
                boolean broken = optifine && in.legacyFabric() && pair(f);
                for (String id : read(f).needs) broken |= lost.contains(id) && !still.contains(id);
                if (!broken) continue;
                if (f.equals(sun)) throw new IOException("Sun Client needs it");
                it.remove();
                out.add(f);
                lost.addAll(read(f).gives);
                more = true;
            }
        }
        return out;
    }

    /** OptiFine and OptiFabric only work together on Legacy Fabric. */
    private static boolean pair(File f) { String n = f.getName().toLowerCase(Locale.ROOT); return n.startsWith("optifine") || n.startsWith("optifabric"); }
}
