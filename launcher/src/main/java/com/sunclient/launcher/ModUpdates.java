package com.sunclient.launcher;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/**
 * Keeps an instance's mods on the newest version made for its Minecraft version and loader, and takes a set of mods along
 * to another Minecraft version. Mods are recognised by the SHA-1 of their file, so jars added by hand are updated too.
 *
 * An update only goes in if the mods still fit together (what each fabric.mod.json asks for), and the old files are kept
 * until the game has run with the new ones: if it crashes while starting, they come back and that version isn't tried again.
 */
final class ModUpdates {
    private ModUpdates() {}

    private static final String FOLDER = ".mod-updates";
    private static final long AGAIN = 6 * 3600_000L, STARTED = 90_000L;
    /** Set while a launcher window is there to show it. */
    static volatile java.util.function.Consumer<String> status;
    /** The last game crashed right after an update, which was undone. */
    static volatile boolean undone;

    /** One mod's step to a newer file. */
    private static final class Step {
        File old, fresh;                       // fresh = downloaded next to the backup, not in mods/ yet
        String title, key, versionId, versionName, url, sha1, filename;
        long size;
        List<Object> dependencies = new ArrayList<Object>();
    }

    // ------------------------------------------------------------------ before Play

    /** Updates what can be updated. Never throws: without a connection the game starts with the mods it has. */
    static int update(Instance in, Installer.Log log, boolean now) {
        undone = false;
        try { return run(in, log, now); }
        catch (Exception e) {
            log.line("Mod updates skipped: " + (e.getMessage() == null ? e.toString() : e.getMessage()));
            if (now) throw new IllegalStateException("Couldn't check for updates: " + e.getMessage(), e);
            return 0;
        }
    }

    private static int run(Instance in, Installer.Log log, boolean now) throws IOException {
        GameVersion v = in.browse();
        if (v.vanilla()) return 0;
        if (!in.packProjectId.isEmpty()) {
            if (now) log.line(in.name + " is a modpack: its author picked the mod versions, so they stay.");
            return 0;
        }
        Map<String, Object> state = state(in);
        if (!now && System.currentTimeMillis() - Json.num(state.get("checked")) < AGAIN) return 0;

        List<File> jars = new ArrayList<File>();
        for (File f : in.modFiles()) {
            String n = f.getName().toLowerCase(Locale.ROOT);
            if (Instance.isDisabled(f) || Removal.noted(f) || n.startsWith("optifine") || n.startsWith("optifabric")) continue;
            Instance.Content c = in.byFile(in.relative(f));
            if (c == null || !c.pinned) jars.add(f);
        }
        if (jars.isEmpty()) return 0;
        say("Checking " + jars.size() + " mods for updates…");
        Set<String> skip = new HashSet<String>();
        for (Object o : Json.arr(state.get("skip"))) skip.add(Json.str(o));
        List<Step> steps = find(in, v, jars, skip, log);
        if (steps.isEmpty()) {
            checked(in, state);
            log.line("Mods are up to date (" + jars.size() + " checked).");
            return 0;
        }

        File fresh = new File(folder(in), "new");
        clear(fresh);
        long bytes = 0;
        for (Step s : steps) bytes += s.size;
        Progress.mods(bytes);
        for (Iterator<Step> it = steps.iterator(); it.hasNext(); ) {
            Step s = it.next();
            say("Updating " + s.title + "…");
            try {
                s.fresh = new File(fresh, s.filename);
                Http.download(s.url, s.fresh, s.sha1);
                Modrinth.checkJava(s.title, s.fresh, in);
            } catch (IOException e) {
                log.line("Kept " + s.title + ": " + e.getMessage());
                it.remove();
            }
        }
        Progress.modsDone();
        addNeeded(in, steps, log);
        if (v != GameVersion.LEGACY) fit(in, steps, log);
        swap(in, steps, state, log);
        clear(fresh);
        checked(in, state);
        return steps.size();
    }

    /** What has a newer file for this version and loader. */
    private static List<Step> find(Instance in, GameVersion v, List<File> jars, Set<String> skip, Installer.Log log) throws IOException {
        List<Step> out = new ArrayList<Step>();
        Map<String, File> byHash = new LinkedHashMap<String, File>();
        for (File f : jars) {
            Instance.Content c = in.byFile(in.relative(f));
            if (c != null && c.projectId.startsWith("cf:") && CurseForge.ready()) {
                try {
                    Map<String, Object> file = CurseForge.newer(c.projectId, c.versionId, v);
                    if (file == null || skip.contains("cf:" + Json.num(file.get("id")))) continue;
                    Step s = new Step();
                    s.old = f; s.title = c.title; s.key = c.projectId;
                    s.versionId = "cf:" + Json.num(file.get("id"));
                    s.versionName = Json.str(file.get("displayName"));
                    s.filename = new File(Json.str(file.get("fileName"))).getName();
                    s.url = CurseForge.downloadUrl(file, c.title);
                    s.sha1 = CurseForge.sha1(file);
                    s.size = Json.num(file.get("fileLength"));
                    out.add(s);
                } catch (IOException e) { log.line("Kept " + c.title + ": " + e.getMessage()); }
            } else byHash.put(Http.sha1(f), f);
        }
        if (byHash.isEmpty()) return out;
        Map<String, Object> have = byHashes("/version_files", byHash.keySet(), null);
        Set<String> known = new LinkedHashSet<String>(byHash.keySet());
        known.retainAll(have.keySet());
        if (known.isEmpty()) return out;
        Map<String, Object> newest = byHashes("/version_files/update", known, v);
        for (String h : known) {
            Map<String, Object> cur = Json.obj(have.get(h)), next = Json.obj(newest.get(h));
            if (next == null || same(cur, next)) continue;
            File f = byHash.get(h);
            String project = Json.str(cur.get("project_id"));
            // someone on releases stays on releases
            if ("release".equals(cur.get("version_type")) && !"release".equals(next.get("version_type"))) {
                try { next = Modrinth.latestVersion(project, Modrinth.Kind.MOD, v); } catch (IOException e) { continue; }
                if (same(cur, next) || !"release".equals(next.get("version_type"))) continue;
            }
            // a file for this version already: only forward. One for another Minecraft version is replaced either way
            boolean fits = Json.arr(cur.get("game_versions")).contains(v.id) && Json.arr(cur.get("loaders")).contains(v.loaderKey);
            if (fits && String.valueOf(next.get("date_published")).compareTo(String.valueOf(cur.get("date_published"))) <= 0) continue;
            if (skip.contains(Json.str(next.get("id")))) continue;
            Map<String, Object> file = Modrinth.primaryFile(next);
            Map<String, Object> hashes = Json.obj(file.get("hashes"));
            Step s = new Step();
            Instance.Content c = in.byFile(in.relative(f));
            s.old = f;
            s.key = project;
            s.title = c != null && c.title != null ? c.title : name(f);
            s.versionId = Json.str(next.get("id"));
            s.versionName = Json.str(next.get("version_number"));
            s.filename = new File(Json.str(file.get("filename"))).getName();
            s.url = Json.str(file.get("url"));
            s.sha1 = hashes == null ? null : Json.str(hashes.get("sha1"));
            s.size = Json.num(file.get("size"));
            s.dependencies = Json.arr(next.get("dependencies"));
            out.add(s);
        }
        return out;
    }

    private static boolean same(Map<String, Object> a, Map<String, Object> b) { return String.valueOf(a.get("id")).equals(String.valueOf(b.get("id"))); }

    private static String name(File f) {
        String n = Removal.read(f).name;
        return n != null ? n : f.getName();
    }

    /** Modrinth's versions for a set of files, by hash. With a version: the newest one for it instead of the file's own. */
    static Map<String, Object> byHashes(String path, Collection<String> hashes, GameVersion v) throws IOException {
        Map<String, Object> body = new LinkedHashMap<String, Object>();
        body.put("hashes", new ArrayList<Object>(hashes));
        body.put("algorithm", "sha1");
        if (v != null) {
            body.put("loaders", new ArrayList<Object>(Collections.singletonList(v.loaderKey)));
            body.put("game_versions", new ArrayList<Object>(Collections.singletonList(v.id)));
        }
        Map<String, Object> r = Json.obj(Json.parse(Http.post(Modrinth.API + path, Json.write(body))));
        return r == null ? new HashMap<String, Object>() : r;
    }

    /** A newer version can need a mod the old one didn't. Without it that update is left out. */
    private static void addNeeded(Instance in, List<Step> steps, Installer.Log log) {
        for (Iterator<Step> it = steps.iterator(); it.hasNext(); ) {
            Step s = it.next();
            Set<String> gives = new HashSet<String>();
            Set<String> missing = new LinkedHashSet<String>();
            for (Info i : infos(in, steps)) gives.addAll(i.gives.keySet());
            for (String id : info(s.fresh).depends.keySet()) if (!builtIn(id) && !gives.contains(id)) missing.add(id);
            if (missing.isEmpty()) continue;
            try {
                for (Object o : s.dependencies) {
                    Map<String, Object> d = Json.obj(o);
                    String id = Json.str(d.get("project_id"));
                    if (!"required".equals(d.get("dependency_type")) || id == null || in.has(id)) continue;
                    Modrinth.Project p = Modrinth.project(id);
                    log.line("The new " + s.title + " needs " + p.title + ".");
                    Modrinth.install(p, in, log);
                }
            } catch (IOException e) {
                log.line("Kept " + s.title + ": " + e.getMessage());
                it.remove();
            }
        }
    }

    // ------------------------------------------------------------------ do they still fit together?

    private static final class Info {
        String id;
        /** Mod ids in the jar with their versions, those of jars inside it too. */
        final Map<String, String> gives = new HashMap<String, String>();
        final Map<String, Object> depends = new HashMap<String, Object>(), breaks = new HashMap<String, Object>();
        Step step;
    }

    private static boolean builtIn(String id) { return id.equals("minecraft") || id.equals("java") || id.equals("fabricloader") || id.equals("fabric-loader"); }

    /** Takes out updates that would break a mod which works now (Iris needs one exact Sodium, for example). */
    private static void fit(Instance in, List<Step> steps, Installer.Log log) {
        Set<String> before = problems(infos(in, Collections.<Step>emptyList())).keySet();
        while (!steps.isEmpty()) {
            Map<String, Step> now = problems(infos(in, steps));
            now.keySet().removeAll(before);
            if (now.isEmpty()) return;
            boolean any = false;
            for (Map.Entry<String, Step> p : now.entrySet()) if (p.getValue() != null && steps.remove(p.getValue())) {
                log.line("Kept " + p.getValue().title + " at its version for now: " + p.getKey() + ".");
                any = true;
            }
            if (!any) { steps.clear(); return; }                     // can't tell which one it is
        }
    }

    private static List<Info> infos(Instance in, List<Step> steps) {
        List<Info> out = new ArrayList<Info>();
        List<File> files = in.modFiles();
        File sun = new File(in.mods(), Addons.MOD_FILE);
        if (sun.isFile()) files.add(sun);
        for (File f : files) {
            if (Instance.isDisabled(f) || Removal.noted(f)) continue;
            Step step = null;
            for (Step s : steps) if (s.old.equals(f)) step = s;
            Info i = info(step == null ? f : step.fresh);
            i.step = step;
            out.add(i);
        }
        return out;
    }

    /** "X needs Y 1.2" → the update that caused it (null = none of them). */
    private static Map<String, Step> problems(List<Info> mods) {
        Map<String, Step> out = new LinkedHashMap<String, Step>();
        for (Info m : mods) {
            for (Map.Entry<String, Object> d : m.depends.entrySet()) {
                if (builtIn(d.getKey())) continue;
                boolean found = false, ok = false;
                Step other = null;
                for (Info o : mods) {
                    String ver = o.gives.get(d.getKey());
                    if (ver == null) continue;
                    found = true;
                    ok |= matches(ver, d.getValue());
                    if (o.step != null) other = o.step;
                }
                if (!ok) out.put(m.id + " needs " + d.getKey() + (found ? " " + d.getValue() : ""), other != null ? other : m.step);
            }
            for (Map.Entry<String, Object> b : m.breaks.entrySet()) for (Info o : mods) {
                String ver = b.getKey().equals(o.id) ? o.gives.get(o.id) : null;
                if (ver != null && matches(ver, b.getValue())) out.put(m.id + " doesn't work with " + o.id + " " + b.getValue(), o.step != null ? o.step : m.step);
            }
        }
        return out;
    }

    private static Info info(File jar) {
        Info i = new Info();
        i.id = jar.getName();
        try (InputStream in = new FileInputStream(jar)) { info(in, i, 0); } catch (Exception ignored) {}
        return i;
    }

    private static void info(InputStream raw, Info m, int depth) throws IOException {
        ZipInputStream z = new ZipInputStream(new BufferedInputStream(raw));
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
            if (e.getName().equals("fabric.mod.json")) {
                Map<String, Object> j;
                try { j = Json.obj(Json.parse(new String(bytes(z), StandardCharsets.UTF_8).replace("\r", "").replace('\n', ' ').replace('\t', ' '))); } catch (RuntimeException bad) { continue; }
                String id = Json.str(j.get("id")), ver = String.valueOf(j.get("version"));
                m.gives.put(id, ver);
                if (j.get("provides") instanceof List) for (Object o : Json.arr(j.get("provides"))) m.gives.put(Json.str(o), ver);
                if (depth > 0) continue;
                m.id = id;
                if (j.get("depends") instanceof Map) m.depends.putAll(Json.obj(j.get("depends")));
                if (j.get("breaks") instanceof Map) m.breaks.putAll(Json.obj(j.get("breaks")));
            } else if (depth < 3 && e.getName().startsWith("META-INF/jars/") && e.getName().endsWith(".jar")) info(new ByteArrayInputStream(bytes(z)), m, depth + 1);
        }
    }

    private static byte[] bytes(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Http.copy(in, out);
        return out.toByteArray();
    }

    /** Fabric's version predicates: a text of terms that must all hold, or a list of such texts of which one must. */
    static boolean matches(String version, Object want) {
        if (want instanceof List) {
            for (Object o : (List<?>) want) if (matches(version, o)) return true;
            return ((List<?>) want).isEmpty();
        }
        for (String term : String.valueOf(want).trim().split("\\s+")) if (!term(version, term)) return false;
        return true;
    }

    private static boolean term(String version, String t) {
        if (t.isEmpty() || t.equals("*")) return true;
        String op = "=";
        for (String o : new String[]{">=", "<=", ">", "<", "=", "^", "~"}) if (t.startsWith(o)) { op = o; t = t.substring(o.length()); break; }
        if (!Character.isDigit(version.isEmpty() ? 'x' : version.charAt(0)) || t.isEmpty() || !Character.isDigit(t.charAt(0)))
            return !op.equals("=") || version.equals(t) || version.contains("$");          // not a number we can compare
        if (op.equals("=") && t.matches("(\\d+\\.)+[xX*].*")) {
            String base = t.replaceAll("[xX*].*$", "");
            return (core(version) + ".").startsWith(base);
        }
        int c = compare(version, t);
        switch (op) {
            case ">=": return c >= 0;
            case "<=": return c <= 0;
            case ">": return c > 0;
            case "<": return c < 0;
            case "^": return c >= 0 && part(version, 0) == part(t, 0);
            case "~": return c >= 0 && part(version, 0) == part(t, 0) && part(version, 1) == part(t, 1);
            default: return c == 0;
        }
    }

    private static String core(String v) { return v.split("[-+]", 2)[0]; }

    private static long part(String v, int i) {
        String[] p = core(v).split("\\.");
        try { return i < p.length ? Long.parseLong(p[i].replaceAll("\\D.*$", "")) : 0; } catch (NumberFormatException e) { return 0; }
    }

    static int compare(String a, String b) {
        int n = Math.max(core(a).split("\\.").length, core(b).split("\\.").length);
        for (int i = 0; i < n; i++) { int c = Long.compare(part(a, i), part(b, i)); if (c != 0) return c; }
        String x = pre(a), y = pre(b);
        if (x == null || y == null) return x == y ? 0 : x == null ? (y.isEmpty() ? 0 : 1) : (x.isEmpty() ? 0 : -1);
        String[] p = x.split("\\."), q = y.split("\\.");
        for (int i = 0; i < Math.max(p.length, q.length); i++) {
            if (i >= p.length) return -1;
            if (i >= q.length) return 1;
            boolean pn = p[i].matches("\\d{1,18}"), qn = q[i].matches("\\d{1,18}");
            int c = pn && qn ? Long.compare(Long.parseLong(p[i]), Long.parseLong(q[i])) : pn ? -1 : qn ? 1 : p[i].compareTo(q[i]);
            if (c != 0) return c;
        }
        return 0;
    }

    /** What comes after "-" (before "+"): null for a release, "" for a bare "-", which sorts before every pre-release. */
    private static String pre(String v) {
        String s = v.split("\\+", 2)[0];
        int d = s.indexOf('-');
        return d < 0 ? null : s.substring(d + 1);
    }

    // ------------------------------------------------------------------ swapping, and back

    private static void swap(Instance in, List<Step> steps, Map<String, Object> state, Installer.Log log) throws IOException {
        File old = new File(folder(in), "old");
        old.mkdirs();
        List<Object> undo = Json.arr(state.get("undo"));           // updates the game hasn't run with yet stay undoable
        for (Iterator<Step> it = steps.iterator(); it.hasNext(); ) {
            Step s = it.next();
            File kept = new File(old, s.old.getName()), to = new File(in.mods(), s.filename);
            if (!s.old.renameTo(kept)) { log.line("Kept " + s.title + ": its file is in use."); it.remove(); continue; }
            if (to.exists() || !s.fresh.renameTo(to)) { kept.renameTo(s.old); log.line("Kept " + s.title + ": couldn't write the new file."); it.remove(); continue; }
            Map<String, Object> u = new LinkedHashMap<String, Object>();
            u.put("old", s.old.getName());
            u.put("new", s.filename);
            u.put("title", s.title);
            u.put("versionId", s.versionId);
            synchronized (in) {
                Instance.Content c = in.byFile(in.relative(s.old));
                if (c != null) {
                    u.put("project", c.projectId);
                    u.put("oldVersionId", c.versionId);
                    u.put("oldVersionName", c.versionName);
                    c.file = "mods/" + s.filename;
                    c.versionId = s.versionId;
                    c.versionName = s.versionName;
                }
            }
            undo.add(u);
            state.put("undo", undo);                              // written each time: a launcher that's quit here can still go back
            write(in, state);
            in.save();
            log.line("Updated " + s.title + " to " + s.versionName + ".");
        }
    }

    /** After the game closed: keeps the updates, or takes them back if it crashed before it was really running. */
    static void played(Instance in, int code, long millis, Installer.Log log) {
        try {
            Map<String, Object> state = state(in);
            List<Object> undo = Json.arr(state.get("undo"));
            if (undo.isEmpty()) return;
            boolean stopped = code == 130 || code == 137 || code == 143;           // quit from outside, not a crash
            if (stopped && millis < STARTED) return;                                // says nothing yet
            if (code == 0 || stopped || millis >= STARTED) { settle(in, state); return; }
            List<Object> skip = Json.arr(state.get("skip"));
            File old = new File(folder(in), "old");
            Collections.reverse(undo);                               // two updates of one mod: the last one first
            for (Object o : undo) {
                Map<String, Object> u = Json.obj(o);
                File kept = new File(old, Json.str(u.get("old"))), now = new File(in.mods(), Json.str(u.get("new")));
                if (!kept.isFile()) continue;
                Modrinth.remove(now);
                if (!kept.renameTo(new File(in.mods(), kept.getName()))) { log.line("Couldn't put " + kept.getName() + " back."); continue; }
                skip.add(u.get("versionId"));
                Instance.Content c = u.get("project") == null ? null : in.content.get(Json.str(u.get("project")));
                if (c != null) {
                    c.file = "mods/" + kept.getName();
                    c.versionId = Json.str(u.get("oldVersionId"));
                    c.versionName = Json.str(u.get("oldVersionName"));
                }
                log.line("Put the old " + u.get("title") + " back.");
            }
            state.put("skip", skip);
            state.remove("undo");
            write(in, state);
            in.save();
            undone = true;
        } catch (Exception e) { log.line("Couldn't undo the mod updates: " + e.getMessage()); }
    }

    private static void settle(Instance in, Map<String, Object> state) throws IOException {
        if (state.remove("undo") == null) return;
        clear(new File(folder(in), "old"));
        write(in, state);
    }

    // ------------------------------------------------------------------ to another Minecraft version

    /** What became of the mods: how many are there, and what has no file for the new version. */
    static final class Moved {
        int installed;
        final List<String> missing = new ArrayList<String>();
    }

    /** Installs into {@code to} what {@code from} has, each in the version made for {@code to}. */
    static Moved move(Instance from, Instance to, Installer.Log log) throws IOException {
        Moved r = new Moved();
        List<File> files = new ArrayList<File>();
        for (File f : from.modFiles()) if (!Instance.isDisabled(f) && !Removal.noted(f)) files.add(f);
        Map<String, String> project = new LinkedHashMap<String, String>();              // file name → project
        Map<String, File> hashes = new LinkedHashMap<String, File>();
        for (File f : files) {
            Instance.Content c = from.byFile(from.relative(f));
            if (c != null) project.put(f.getName(), c.projectId); else hashes.put(Http.sha1(f), f);
        }
        if (!hashes.isEmpty()) for (Map.Entry<String, Object> e : byHashes("/version_files", hashes.keySet(), null).entrySet())
            if (hashes.containsKey(e.getKey())) project.put(hashes.get(e.getKey()).getName(), Json.str(Json.obj(e.getValue()).get("project_id")));
        int n = 0;
        for (File f : files) {
            n++;
            Instance.Content c = from.byFile(from.relative(f));
            String title = c != null && c.title != null ? c.title : name(f), id = project.get(f.getName());
            say("Mod " + n + " of " + files.size() + ": " + title + "…");
            if (id == null) { r.missing.add(title); log.line("No source known for " + f.getName() + "."); continue; }
            try {
                if (!to.has(id)) {
                    if (id.startsWith("cf:")) CurseForge.install(CurseForge.project(id), to, log);
                    else Modrinth.install(Modrinth.project(id), to, log);
                }
                r.installed++;
            } catch (IOException e) {
                r.missing.add(title);
                log.line(title + ": " + e.getMessage());
            }
        }
        return r;
    }

    // ------------------------------------------------------------------ state

    private static File folder(Instance in) { return new File(in.dir, FOLDER); }

    private static Map<String, Object> state(Instance in) {
        try {
            File f = new File(folder(in), "state.json");
            if (f.isFile()) return new LinkedHashMap<String, Object>(Json.obj(Json.parse(Installer.readFile(f))));
        } catch (Exception ignored) {}
        return new LinkedHashMap<String, Object>();
    }

    private static void checked(Instance in, Map<String, Object> state) throws IOException {
        state.put("checked", System.currentTimeMillis());
        write(in, state);
    }

    private static void write(Instance in, Map<String, Object> state) throws IOException {
        folder(in).mkdirs();
        try (OutputStream out = new FileOutputStream(new File(folder(in), "state.json"))) { out.write(Json.write(state).getBytes(StandardCharsets.UTF_8)); }
    }

    /** Empties one of our own two folders (jars only). */
    private static void clear(File dir) {
        File[] fs = dir.listFiles();
        if (fs != null) for (File f : fs) if (f.isFile()) f.delete();
    }

    private static void say(String s) {
        java.util.function.Consumer<String> c = status;
        if (c != null) c.accept(s);
    }
}
