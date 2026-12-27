package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.io.*;
import java.util.*;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Brings resource packs, the server list and worlds over from other launchers on this computer. Everything is copied:
 * the other launcher's folders are only read. Packs and worlds go to the instance you play for their Minecraft
 * version; ones without such an instance are kept, sorted by version, in Imported/ in the data folder. Servers are
 * added to every instance's list.
 */
final class Migrate {
    private Migrate() {}

    // ------------------------------------------------------------------ what was found

    static final class Pack {
        final File file; final String version; final long size;
        Pack(File file, String version, long size) { this.file = file; this.version = version; this.size = size; }
        String key() { return file.getName() + "|" + size; }
    }

    static final class World {
        final File dir; final String version; final long size, levelSize;
        World(File dir, String version, long size, long levelSize) { this.dir = dir; this.version = version; this.size = size; this.levelSize = levelSize; }
        String key() { return dir.getName() + "|" + levelSize; }
    }

    static final class Server {
        final Map<String, Object> tag; final String ip;
        Server(Map<String, Object> tag, String ip) { this.tag = tag; this.ip = ip; }
    }

    static final class Source {
        final String label; final File dir;
        final List<Pack> packs = new ArrayList<Pack>();
        final List<World> worlds = new ArrayList<World>();
        final List<Server> servers = new ArrayList<Server>();
        boolean on = true;
        Source(String label, File dir) { this.label = label; this.dir = dir; }
        boolean empty() { return packs.isEmpty() && worlds.isEmpty() && servers.isEmpty(); }
    }

    // ------------------------------------------------------------------ finding other launchers

    static List<Source> find(Paths paths) {
        List<Source> out = new ArrayList<Source>();
        Set<String> seen = new HashSet<String>();
        String home = System.getProperty("user.home");
        File data = Platform.isWindows() && System.getenv("APPDATA") != null ? new File(System.getenv("APPDATA"))
                : Platform.isMac() ? new File(home, "Library/Application Support") : new File(home, ".local/share");
        File mc = Platform.isWindows() ? new File(data, ".minecraft") : Platform.isMac() ? new File(data, "minecraft") : new File(home, ".minecraft");
        add(out, seen, paths, mc, "Minecraft folder");
        for (File dir : profileDirs(new File(mc, "launcher_profiles.json"))) add(out, seen, paths, dir, "Minecraft Launcher · " + dir.getName());
        String[][] roots = {
                {"PrismLauncher/instances", "Prism Launcher"}, {"PolyMC/instances", "PolyMC"}, {"MultiMC/instances", "MultiMC"},
                {"ModrinthApp/profiles", "Modrinth App"}, {"com.modrinth.theseus/profiles", "Modrinth App"},
                {"ATLauncher/instances", "ATLauncher"}, {"gdlauncher_carbon/data/instances", "GDLauncher"},
        };
        for (String[] r : roots) instancesIn(out, seen, paths, new File(data, r[0]), r[1]);
        instancesIn(out, seen, paths, new File(home, "Documents/curseforge/minecraft/Instances"), "CurseForge");
        instancesIn(out, seen, paths, new File(home, "curseforge/minecraft/Instances"), "CurseForge");
        return out;
    }

    /** A folder the user picked: a game folder itself, or a folder of instances. */
    static List<Source> folder(Paths paths, File dir) {
        List<Source> out = new ArrayList<Source>();
        Set<String> seen = new HashSet<String>();
        add(out, seen, paths, dir, "Folder · " + dir.getName());
        if (out.isEmpty()) {
            instancesIn(out, seen, paths, dir, dir.getName());
            for (String sub : new String[]{"instances", "Instances", "profiles"}) instancesIn(out, seen, paths, new File(dir, sub), dir.getName());
        }
        return out;
    }

    private static void instancesIn(List<Source> out, Set<String> seen, Paths paths, File root, String label) {
        File[] kids = root.listFiles();
        if (kids == null) return;
        Arrays.sort(kids);
        for (File k : kids) if (k.isDirectory() && !k.getName().startsWith(".")) add(out, seen, paths, gameDir(k), label + " · " + k.getName());
    }

    private static File gameDir(File instance) {
        for (String sub : new String[]{".minecraft", "minecraft", "instance"}) {
            File f = new File(instance, sub);
            if (f.isDirectory()) return f;
        }
        return instance;
    }

    /** Game folders set in the official launcher's installations. */
    private static List<File> profileDirs(File profiles) {
        List<File> out = new ArrayList<File>();
        if (!profiles.isFile()) return out;
        try {
            Matcher m = Pattern.compile("\"gameDir\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(read(profiles));
            while (m.find()) {
                File f = new File(m.group(1).replace("\\\\", "\\").replace("\\/", "/").replace("\\\"", "\""));
                if (f.isDirectory()) out.add(f);
            }
        } catch (IOException ignored) {}
        return out;
    }

    private static void add(List<Source> out, Set<String> seen, Paths paths, File dir, String label) {
        if (!dir.isDirectory()) return;
        String canon;
        try {
            canon = dir.getCanonicalPath();
            String own = paths.base.getCanonicalPath();
            if (canon.equals(own) || canon.startsWith(own + File.separator)) return;      // Sun Client's own instances
        } catch (IOException e) { return; }
        if (!seen.add(canon)) return;
        Source s = scan(dir, label);
        if (!s.empty()) out.add(s);
    }

    static Source scan(File game, String label) {
        Source s = new Source(label, game);
        File[] packs = new File(game, "resourcepacks").listFiles();
        if (packs != null) for (File p : packs) {
            String format = p.isDirectory() ? packFormatDir(p) : p.getName().toLowerCase(Locale.ROOT).endsWith(".zip") ? packFormatZip(p) : null;
            if (format != null) s.packs.add(new Pack(p, packVersion(format), size(p)));
        }
        File[] saves = new File(game, "saves").listFiles();
        if (saves != null) for (File w : saves) {
            File level = new File(w, "level.dat");
            if (w.isDirectory() && level.isFile()) s.worlds.add(new World(w, worldVersion(level), size(w), level.length()));
        }
        File servers = new File(game, "servers.dat");
        if (servers.isFile()) {
            try {
                Object list = Nbt.read(servers).get("servers");
                if (list instanceof Nbt.Tags) for (Object o : (Nbt.Tags) list) {
                    if (!(o instanceof Map)) continue;
                    @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) o;
                    Object ip = m.get("ip");
                    if (ip instanceof String && !((String) ip).trim().isEmpty()) s.servers.add(new Server(m, ipKey((String) ip)));
                }
            } catch (IOException ignored) {}
        }
        return s;
    }

    // ------------------------------------------------------------------ versions

    private static final Pattern FORMAT = Pattern.compile("\"(?:pack_format|min_format)\"\\s*:\\s*\\[?\\s*(\\d+)");

    private static String packFormatDir(File dir) {
        File meta = new File(dir, "pack.mcmeta");
        try { return meta.isFile() ? formatOf(read(meta)) : null; } catch (IOException e) { return null; }
    }

    private static String packFormatZip(File zip) {
        try {
            ZipFile z = new ZipFile(zip);
            try {
                ZipEntry e = z.getEntry("pack.mcmeta");
                if (e == null) {                                    // some packs sit one folder deep
                    for (Enumeration<? extends ZipEntry> en = z.entries(); en.hasMoreElements(); ) {
                        ZipEntry x = en.nextElement();
                        if (x.getName().matches("[^/]+/pack\\.mcmeta")) { e = x; break; }
                    }
                }
                if (e == null) return null;
                ByteArrayOutputStream b = new ByteArrayOutputStream();
                InputStream in = z.getInputStream(e);
                try { Http.copy(in, b); } finally { in.close(); }
                return formatOf(new String(b.toByteArray(), "UTF-8"));
            } finally { z.close(); }
        } catch (IOException | RuntimeException e) { return null; }
    }

    private static String formatOf(String mcmeta) {
        Matcher m = FORMAT.matcher(mcmeta);
        return m.find() ? m.group(1) : "1";
    }

    /** Resource pack format → the newest Minecraft version that uses it. */
    private static final int[] FORMATS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 12, 13, 15, 18, 22, 32, 34, 42, 46, 55, 63, 64, 69, 75};
    private static final String[] FORMAT_VERSIONS = {"1.8.9", "1.10.2", "1.12.2", "1.14.4", "1.16.1", "1.16.5", "1.17.1", "1.18.2", "1.19.2",
            "1.19.3", "1.19.4", "1.20.1", "1.20.2", "1.20.4", "1.20.6", "1.21.1", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.8", "1.21.10", "1.21.11"};

    static String packVersion(String format) {
        int f;
        try { f = Integer.parseInt(format); } catch (NumberFormatException e) { return "1.8.9"; }
        for (int i = 0; i < FORMATS.length; i++) if (f <= FORMATS[i]) return FORMAT_VERSIONS[i];
        return f < 80 ? "1.21.11" : "26";
    }

    /** level.dat's version name; worlds from before 1.9 have none. Null for snapshots and unreadable files. */
    static String worldVersion(File level) {
        try {
            Map<String, Object> data = Nbt.compound(Nbt.read(level), "Data");
            Map<String, Object> v = Nbt.compound(data, "Version");
            if (v == null) return data != null && data.get("DataVersion") == null ? "1.8" : null;
            Object name = v.get("Name");
            return name instanceof String && ((String) name).matches("\\d+(\\.\\d+)+") ? (String) name : null;
        } catch (IOException | RuntimeException e) { return null; }
    }

    /** "1.21.4" → "1.21", "26.4" → "26": versions that share packs and can open each other's worlds. */
    static String family(String v) {
        if (v == null) return null;
        String[] p = v.split("\\.");
        return p[0].equals("1") && p.length > 1 ? p[0] + "." + p[1] : p[0];
    }

    static int compare(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    private static int num(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; } }

    /**
     * The Sun Client version an item goes to: same family. Worlds only go to the same or a newer version (an older
     * game would break them); packs to the closest.
     */
    static String target(String version, Collection<String> have, boolean world) {
        String fam = family(version);
        if (fam == null) return null;
        String up = null, down = null;
        for (String h : have) {
            if (!fam.equals(family(h))) continue;
            if (compare(h, version) >= 0) { if (up == null || compare(h, up) < 0) up = h; }
            else if (down == null || compare(h, down) > 0) down = h;
        }
        return up != null ? up : world ? null : down;
    }

    static String folderName(String version) {
        String fam = family(version);
        return fam == null ? "Snapshots and unknown" : fam.equals("1.8") ? "1.8 and older" : fam.contains(".") ? fam : fam + ".x";
    }

    // ------------------------------------------------------------------ copying

    static final class Result {
        int packs, worlds, servers, packsKept, worldsKept, skipped;
        File imported;
    }

    interface Progress { void at(String what, long done, long total); }

    static Result run(Paths paths, Map<String, Instance> byVersion, List<Instance> all, List<Source> sources,
                      boolean packs, boolean servers, boolean worlds, Progress progress) throws IOException {
        Result r = new Result();
        r.imported = new File(paths.base, "Imported");
        Set<String> donePacks = new HashSet<String>(), doneWorlds = new HashSet<String>();
        long total = 0;
        for (Source s : sources) if (s.on) {
            if (packs) for (Pack p : s.packs) if (donePacks.add(p.key())) total += p.size;
            if (worlds) for (World w : s.worlds) if (doneWorlds.add(w.key())) total += w.size;
        }
        donePacks.clear();
        doneWorlds.clear();
        long[] done = {0};
        for (Source s : sources) {
            if (!s.on) continue;
            if (packs) for (Pack p : s.packs) {
                if (!donePacks.add(p.key())) continue;
                String to = target(p.version, byVersion.keySet(), false);
                File dir = to != null ? new File(byVersion.get(to).dir, "resourcepacks") : new File(r.imported, "Resource packs/" + folderName(p.version));
                File dest = new File(dir, p.file.getName());
                if (dest.exists()) { r.skipped++; done[0] += p.size; continue; }
                progress.at(p.file.getName(), done[0], total);
                copy(p.file, dest, done, total, progress, p.file.getName());
                if (to != null) r.packs++; else r.packsKept++;
            }
            if (worlds) for (World w : s.worlds) {
                if (!doneWorlds.add(w.key())) continue;
                String to = target(w.version, byVersion.keySet(), true);
                File dir = to != null ? new File(byVersion.get(to).dir, "saves") : new File(r.imported, "Worlds/" + folderName(w.version));
                File dest = new File(dir, w.dir.getName());
                if (new File(dest, "level.dat").length() == w.levelSize) { r.skipped++; done[0] += w.size; continue; }   // already brought over
                for (int i = 2; dest.exists(); i++) dest = new File(dir, w.dir.getName() + " (" + i + ")");
                copy(w.dir, dest, done, total, progress, w.dir.getName());
                new File(dest, "session.lock").delete();
                if (to != null) r.worlds++; else r.worldsKept++;
            }
        }
        if (servers) {
            List<Server> list = new ArrayList<Server>();
            Set<String> ips = new HashSet<String>();
            for (Source s : sources) if (s.on) for (Server v : s.servers) if (ips.add(v.ip)) list.add(v);
            for (Instance in : all) {
                int added = addServers(new File(in.dir, "servers.dat"), list);
                r.servers = Math.max(r.servers, added);
            }
        }
        return r;
    }

    /** Adds the servers this list doesn't have yet, at the end. Returns how many. */
    @SuppressWarnings("unchecked")
    static int addServers(File file, List<Server> servers) throws IOException {
        Map<String, Object> root = file.isFile() ? Nbt.read(file) : new LinkedHashMap<String, Object>();
        Object o = root.get("servers");
        Nbt.Tags list = o instanceof Nbt.Tags ? (Nbt.Tags) o : new Nbt.Tags((byte) 10);
        Set<String> have = new HashSet<String>();
        for (Object e : list) if (e instanceof Map && ((Map<String, Object>) e).get("ip") instanceof String) have.add(ipKey((String) ((Map<String, Object>) e).get("ip")));
        int added = 0;
        for (Server s : servers) if (have.add(s.ip)) { list.add(new LinkedHashMap<String, Object>(s.tag)); added++; }
        if (added == 0) return 0;
        list.type = 10;
        root.put("servers", list);
        file.getParentFile().mkdirs();
        Nbt.write(file, root);
        return added;
    }

    static String ipKey(String ip) {
        String s = ip.trim().toLowerCase(Locale.ROOT);
        return s.endsWith(":25565") ? s.substring(0, s.length() - 6) : s;
    }

    private static void copy(File from, File to, long[] done, long total, Progress progress, String what) throws IOException {
        if (from.isDirectory()) {
            File[] kids = from.listFiles();
            if (kids == null) return;
            to.mkdirs();
            for (File k : kids) copy(k, new File(to, k.getName()), done, total, progress, what);
            return;
        }
        if (!from.isFile()) return;
        to.getParentFile().mkdirs();
        File part = new File(to.getPath() + ".part");
        InputStream in = new FileInputStream(from);
        OutputStream out = new FileOutputStream(part);
        long last = 0;
        try {
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) > 0; ) {
                out.write(buf, 0, n);
                done[0] += n;
                long now = System.currentTimeMillis();
                if (now - last > 200) { last = now; progress.at(what, done[0], total); }
            }
        } finally { in.close(); out.close(); }
        if (!part.renameTo(to)) { part.delete(); throw new IOException("can't write " + to); }
        to.setLastModified(from.lastModified());
    }

    static long size(File f) {
        if (f.isFile()) return f.length();
        long n = 0;
        File[] kids = f.listFiles();
        if (kids != null) for (File k : kids) n += size(k);
        return n;
    }

    private static String read(File f) throws IOException {
        return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8");
    }

    static String bytes(long n) {
        if (n < 1 << 20) return Math.max(1, n >> 10) + " KB";
        if (n < 1L << 30) return (n >> 20) + " MB";
        return String.format(Locale.ROOT, "%.1f GB", n / (double) (1L << 30));
    }

    // ------------------------------------------------------------------ in the launcher

    /** First start: look around, and ask once if there's anything to bring. {@code after} runs either way. */
    static void offer(final LauncherWindow app, final Runnable after) {
        final List<List<Source>> found = new ArrayList<List<Source>>();
        app.job(() -> found.add(find(app.paths)), e -> {
            List<Source> list = found.isEmpty() ? Collections.<Source>emptyList() : found.get(0);
            app.settings.migrateAsked = true;
            app.settings.save();
            if (!list.isEmpty() && app.frame != null) new Dialog(app, list, true).show();
            if (after != null) after.run();
        });
    }

    /** Settings → Bring over: look, then show what's there (or a way to pick a folder). */
    static void open(final LauncherWindow app) {
        app.setStatus("Looking for other launchers…", Ui.MUTED);
        final List<List<Source>> found = new ArrayList<List<Source>>();
        app.job(() -> found.add(find(app.paths)), e -> {
            app.setStatus("", Ui.MUTED);
            new Dialog(app, found.isEmpty() ? new ArrayList<Source>() : found.get(0), false).show();
        });
    }

    /** Versions Sun Client has an instance of → the instance packs and worlds go to. */
    static Map<String, Instance> targets(LauncherWindow app) {
        Map<String, Instance> m = new LinkedHashMap<String, Instance>();
        for (Instance in : app.instances.all()) {
            if (m.containsKey(in.version)) continue;
            Instance pick = app.instanceFor(GameVersion.of(in.version));
            m.put(in.version, pick != null && pick.version.equals(in.version) ? pick : in);
        }
        return m;
    }

    private static final class Dialog {
        final LauncherWindow app;
        final List<Source> sources;
        final boolean first;
        boolean packs = true, servers = true, worlds = true, go;
        JDialog d;
        Ui.Card card;

        Dialog(LauncherWindow app, List<Source> sources, boolean first) {
            this.app = app;
            this.sources = new ArrayList<Source>(sources);
            this.first = first;
        }

        void show() {
            d = new JDialog(app.frame, true);
            d.setUndecorated(true);
            d.setBackground(new Color(0, 0, 0, 0));
            card = new Ui.Card(new BorderLayout());
            card.fill = Ui.SURFACE_SOLID;
            card.stroke = Ui.BORDER_STRONG;
            card.radius = 12;
            d.setContentPane(card);
            card.registerKeyboardAction(new ActionListener() { public void actionPerformed(ActionEvent e) { d.dispose(); } },
                    KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
            build();
            d.setLocationRelativeTo(app.frame);
            d.setVisible(true);
            if (go) start();
        }

        void build() {
            card.removeAll();
            final int w = 520, inner = w - 48;
            Ui.Col col = new Ui.Col(0, 22, 24, 20, 24);
            col.add(new Ui.Para(first ? "Coming from another launcher?" : "Bring over from other launchers", Ui.font(Ui.BOLD, 18f), Ui.TEXT, 0, inner));
            col.add(Ui.gap(8));
            col.add(new Ui.Para(sources.isEmpty()
                    ? "No other launchers found on this computer. If yours keeps its files somewhere else, choose its folder."
                    : "Bring your resource packs, servers and worlds into Sun Client. They're copied: nothing changes in the other launcher. "
                    + "Packs and worlds go to the instance for their Minecraft version.", Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 0, inner));
            if (!sources.isEmpty()) {
                col.add(Ui.gap(16));
                Set<String> pk = new HashSet<String>(), wk = new HashSet<String>(), sk = new HashSet<String>();
                long wsize = 0, psize = 0;
                for (Source s : sources) if (s.on) {
                    for (Pack p : s.packs) if (pk.add(p.key())) psize += p.size;
                    for (World x : s.worlds) if (wk.add(x.key())) wsize += x.size;
                    for (Server v : s.servers) sk.add(v.ip);
                }
                col.add(kind("Resource packs", pk.size() + (pk.isEmpty() ? "" : " · " + bytes(psize)), packs, v -> packs = v));
                col.add(Ui.gap(6));
                col.add(kind("Server list", sk.size() + " servers, added to every instance", servers, v -> servers = v));
                col.add(Ui.gap(6));
                col.add(kind("Worlds", wk.size() + (wk.isEmpty() ? "" : " · " + bytes(wsize)), worlds, v -> worlds = v));
                col.add(Ui.gap(16));
                col.add(Ui.label("FROM", Ui.BOLD, 11f, Ui.MUTED));
                col.add(Ui.gap(6));
                Ui.Col list = new Ui.Col(8);
                for (final Source s : sources) {
                    Ui.Row row = new Ui.Row(12);
                    row.add(new Ui.Toggle(s.on, v -> { s.on = v; rebuild(); }));
                    Ui.Col text = new Ui.Col(2);
                    text.add(Ui.label(s.label, Ui.MEDIUM, 13.5f, Ui.TEXT));
                    List<String> bits = new ArrayList<String>();
                    if (!s.packs.isEmpty()) bits.add(s.packs.size() + (s.packs.size() == 1 ? " pack" : " packs"));
                    if (!s.worlds.isEmpty()) bits.add(s.worlds.size() + (s.worlds.size() == 1 ? " world" : " worlds"));
                    if (!s.servers.isEmpty()) bits.add(s.servers.size() + (s.servers.size() == 1 ? " server" : " servers"));
                    text.add(Ui.caption(join(bits) + "  ·  " + s.dir.getPath()));
                    row.add(Ui.flex(text));
                    list.add(row);
                }
                JScrollPane sp = Ui.scroll(list);
                list.setSize(inner - 12, 10);
                int h = Math.min(list.getPreferredSize().height, 220);
                sp.setPreferredSize(new Dimension(inner, h));
                col.add(sp);
            }
            col.add(Ui.gap(20));
            Ui.Row buttons = new Ui.Row(8);
            buttons.add(new Ui.Button("Choose a folder…", Icons.FOLDER.size(15), Ui.Button.GHOST, 34, () -> pickFolder()));
            buttons.add(Ui.flex(Ui.space(1, 1)));
            buttons.add(new Ui.Button(first ? "Not now" : "Close", null, Ui.Button.GHOST, 34, () -> d.dispose()));
            boolean any = false;
            for (Source s : sources) any |= s.on;
            if (any && (packs || servers || worlds))
                buttons.add(new Ui.Button("Bring it over", null, Ui.Button.PRIMARY, 34, () -> { go = true; d.dispose(); }));
            col.add(buttons);
            card.add(col);
            col.setSize(w, 10);
            d.setSize(w, col.getPreferredSize().height);
            card.revalidate();
            card.repaint();
        }

        void rebuild() {
            Point at = d.getLocation();
            int old = d.getHeight();
            build();
            d.setLocation(at.x, at.y + (old - d.getHeight()) / 2);
        }

        JComponent kind(String title, String detail, boolean on, java.util.function.Consumer<Boolean> set) {
            Ui.Row row = new Ui.Row(12);
            row.add(new Ui.Toggle(on, v -> { set.accept(v); rebuild(); }));
            row.add(Ui.label(title, Ui.MEDIUM, 13.5f, Ui.TEXT));
            row.add(Ui.flex(Ui.space(1, 1)));
            row.add(Ui.caption(detail));
            return row;
        }

        void pickFolder() {
            File dir = chooseFolder(d);
            if (dir == null) return;
            List<Source> more = folder(app.paths, dir);
            if (more.isEmpty()) {
                Dialogs.choose(app.frame, "Nothing to bring over there", "That folder has no resource packs, worlds or servers.dat. Pick the folder that holds "
                        + "\"resourcepacks\" and \"saves\", or a launcher's instances folder.", "OK", null);
                return;
            }
            Set<String> have = new HashSet<String>();
            for (Source s : sources) have.add(s.dir.getAbsolutePath());
            for (Source s : more) if (have.add(s.dir.getAbsolutePath())) sources.add(s);
            rebuild();
        }

        void start() {
            if (GameSession.open(app.paths) || app.running) {
                Dialogs.choose(app.frame, "Close the game first", "Minecraft keeps its server list in memory and would save over the new one. "
                        + "Close the game, then bring your things over from Settings.", "OK", null);
                return;
            }
            final Map<String, Instance> targets = targets(app);
            final List<Instance> all = app.instances.all();
            final Result[] res = new Result[1];
            app.job(() -> res[0] = run(app.paths, targets, all, sources, packs, servers, worlds, (what, done, total) ->
                    SwingUtilities.invokeLater(() -> app.setStatus("Bringing over " + what + (total > 0 ? "  " + (int) (done * 100 / total) + "%" : ""), Ui.MUTED))), e -> {
                if (e != null) { app.setStatus("Couldn't bring everything over: " + e.getMessage(), Ui.RED); return; }
                Result r = res[0];
                app.setStatus("Brought over " + r.packs + " packs, " + r.worlds + " worlds and " + r.servers + " servers.", Ui.ACCENT);
                done(r);
            });
        }

        void done(final Result r) {
            List<String> got = new ArrayList<String>();
            if (packs) got.add(r.packs + (r.packs == 1 ? " resource pack" : " resource packs"));
            if (worlds) got.add(r.worlds + (r.worlds == 1 ? " world" : " worlds"));
            if (servers) got.add(r.servers + (r.servers == 1 ? " server" : " servers"));
            String msg = "Brought over " + join(got) + ".";
            if (r.skipped > 0) msg += " " + r.skipped + (r.skipped == 1 ? " was" : " were") + " already here.";
            boolean kept = r.packsKept + r.worldsKept > 0;
            if (kept) msg += "\n\n" + (r.packsKept + r.worldsKept) + " are for Minecraft versions you have no instance of. They're sorted into folders by "
                    + "version in Imported, in the data folder: make an instance of that version and copy them in.";
            if (Dialogs.choose(app.frame, "All done", msg, "Done", kept ? "Open Imported" : null) == 1) { try { r.imported.mkdirs(); Platform.open(r.imported); } catch (IOException ignored) {} }
        }
    }

    static File chooseFolder(Window owner) {
        if (Platform.isMac()) {
            System.setProperty("apple.awt.fileDialogForDirectories", "true");
            try {
                FileDialog fd = owner instanceof Frame ? new FileDialog((Frame) owner, "Choose the other launcher's folder", FileDialog.LOAD)
                        : new FileDialog((java.awt.Dialog) owner, "Choose the other launcher's folder", FileDialog.LOAD);
                fd.setVisible(true);
                return fd.getFile() == null ? null : new File(fd.getDirectory(), fd.getFile());
            } finally { System.setProperty("apple.awt.fileDialogForDirectories", "false"); }
        }
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Choose the other launcher's folder");
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        return fc.showOpenDialog(owner) == JFileChooser.APPROVE_OPTION ? fc.getSelectedFile() : null;
    }

    private static String join(List<String> l) {
        if (l.isEmpty()) return "nothing";
        if (l.size() == 1) return l.get(0);
        return String.join(", ", l.subList(0, l.size() - 1)) + " and " + l.get(l.size() - 1);
    }
}
