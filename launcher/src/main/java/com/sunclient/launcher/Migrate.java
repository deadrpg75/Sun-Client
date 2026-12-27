package com.sunclient.launcher;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.KeyEvent;
import java.io.*;
import java.util.*;
import java.util.List;
import java.awt.image.BufferedImage;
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
        String key() { return "p:" + file.getName() + "|" + size; }
    }

    static final class World {
        final File dir; final String version; final long size, levelSize;
        World(File dir, String version, long size, long levelSize) { this.dir = dir; this.version = version; this.size = size; this.levelSize = levelSize; }
        String key() { return "w:" + dir.getName() + "|" + levelSize; }
    }

    static final class Server {
        final Map<String, Object> tag; final String ip;
        Server(Map<String, Object> tag, String ip) { this.tag = tag; this.ip = ip; }
        String key() { return "s:" + ip; }
        String name() { Object n = tag.get("name"); return n instanceof String && !((String) n).trim().isEmpty() ? (String) n : ip; }
    }

    /** One game folder: a launcher's shared folder or one of its instances. */
    static final class Source {
        final String label; final File dir;
        final List<Pack> packs = new ArrayList<Pack>();
        final List<World> worlds = new ArrayList<World>();
        final List<Server> servers = new ArrayList<Server>();
        Source(String label, File dir) { this.label = label; this.dir = dir; }
        boolean empty() { return packs.isEmpty() && worlds.isEmpty() && servers.isEmpty(); }
    }

    /** A launcher on this computer, with its icon and the game folders it keeps. */
    static final class Client {
        final String name;
        final List<Source> sources = new ArrayList<Source>();
        BufferedImage icon;
        boolean installed, on = true;
        Client(String name) { this.name = name; }
        int packs() { int n = 0; for (Source s : sources) n += s.packs.size(); return n; }
        int worlds() { int n = 0; for (Source s : sources) n += s.worlds.size(); return n; }
        int servers() { int n = 0; for (Source s : sources) n += s.servers.size(); return n; }
        boolean empty() { return sources.isEmpty(); }
    }

    // ------------------------------------------------------------------ finding other launchers

    /** Launchers and where they keep things: name, macOS app names, Windows programs, game folders, instance folders. */
    private static final class Known {
        final String name; final String[] apps, exes, dirs, roots;
        Known(String name, String[] apps, String[] exes, String[] dirs, String[] roots) { this.name = name; this.apps = apps; this.exes = exes; this.dirs = dirs; this.roots = roots; }
    }

    private static String[] a(String... s) { return s; }

    /** Paths start with "data:" (Application Support / %APPDATA%), "home:" or "local:" (%LOCALAPPDATA%), "pf:" / "pf86:" (Program Files). */
    private static final Known[] KNOWN = {
            new Known("Minecraft", a("Minecraft.app", "Minecraft Launcher.app"),
                    a("pf86:Minecraft Launcher/MinecraftLauncher.exe", "pf:Minecraft Launcher/MinecraftLauncher.exe", "C:/XboxGames/Minecraft Launcher/Content/Minecraft.exe"),
                    a("minecraft"), a()),
            new Known("OneClient", a("OneClient.app"), a("local:OneClient/OneClient.exe", "local:Programs/OneClient/OneClient.exe"),
                    a("data:Polyfrost/OneClient/.minecraft"), a("data:Polyfrost/OneClient/clusters")),
            new Known("Prism Launcher", a("Prism Launcher.app", "PrismLauncher.app"), a("local:Programs/PrismLauncher/prismlauncher.exe"),
                    a(), a("data:PrismLauncher/instances")),
            new Known("Modrinth App", a("Modrinth App.app"), a("local:Modrinth App/Modrinth App.exe", "pf:Modrinth App/Modrinth App.exe"),
                    a(), a("data:ModrinthApp/profiles", "data:com.modrinth.theseus/profiles")),
            new Known("CurseForge", a("CurseForge.app"), a("local:Programs/CurseForge Windows/CurseForge.exe"),
                    a(), a("home:Documents/curseforge/minecraft/Instances", "home:curseforge/minecraft/Instances")),
            new Known("PolyMC", a("PolyMC.app"), a("local:Programs/PolyMC/polymc.exe"), a(), a("data:PolyMC/instances")),
            new Known("MultiMC", a("MultiMC.app"), a(), a(), a("data:MultiMC/instances")),
            new Known("ATLauncher", a("ATLauncher.app"), a("data:ATLauncher/ATLauncher.exe"), a(), a("data:ATLauncher/instances")),
            // clients: their own folders are searched (layouts change between versions), plus the shared Minecraft folder they also use
            new Known("Lunar Client", a("Lunar Client.app"), a("local:Programs/lunarclient/Lunar Client.exe", "local:Programs/Lunar Client/Lunar Client.exe"),
                    a("minecraft", "deep:home:.lunarclient"), a()),
            new Known("Dawn", a("Dawn.app", "Dawn Launcher.app"), a("local:Programs/dawn/Dawn.exe", "local:Programs/Dawn Launcher/Dawn Launcher.exe", "local:Programs/dawn-launcher/Dawn Launcher.exe"),
                    a("deep:data:dawn", "deep:data:Dawn", "deep:data:dawn-launcher", "deep:data:Dawn Launcher", "deep:home:.dawn"), a()),
            new Known("Badlion Client", a("Badlion Client.app"), a("local:Programs/Badlion Client/Badlion Client.exe", "pf:Badlion Client/Badlion Client.exe"),
                    a("minecraft", "deep:data:Badlion Client", "deep:data:.badlion"), a()),
            new Known("Feather", a("Feather Launcher.app", "Feather.app"), a("local:Programs/feather-launcher/Feather Launcher.exe", "local:Programs/Feather Launcher/Feather Launcher.exe"),
                    a("minecraft", "deep:data:feather", "deep:data:.feather"), a()),
            new Known("LabyMod", a("LabyMod Launcher.app", "LabyMod.app"), a("local:Programs/labymodlauncher/LabyMod Launcher.exe", "local:Programs/LabyMod Launcher/LabyMod Launcher.exe"),
                    a("minecraft", "deep:data:.labymod", "deep:data:LabyMod", "deep:home:.labymod"), a()),
            new Known("GDLauncher", a("GDLauncher.app"), a("local:Programs/GDLauncher/GDLauncher.exe"), a(), a("data:gdlauncher_carbon/data/instances")),
    };

    private static File where(String p) {
        String home = System.getProperty("user.home");
        File data = Platform.isWindows() && System.getenv("APPDATA") != null ? new File(System.getenv("APPDATA"))
                : Platform.isMac() ? new File(home, "Library/Application Support") : new File(home, ".local/share");
        if (p.equals("minecraft")) return Platform.isWindows() ? new File(data, ".minecraft") : Platform.isMac() ? new File(data, "minecraft") : new File(home, ".minecraft");
        int c = p.indexOf(':');
        String kind = c > 1 ? p.substring(0, c) : "", rest = c > 1 ? p.substring(c + 1) : p;
        if (kind.equals("data")) return new File(data, rest);
        if (kind.equals("home")) return new File(home, rest);
        if (kind.equals("local")) return System.getenv("LOCALAPPDATA") == null ? null : new File(System.getenv("LOCALAPPDATA"), rest);
        if (kind.equals("pf")) return System.getenv("ProgramFiles") == null ? null : new File(System.getenv("ProgramFiles"), rest);
        if (kind.equals("pf86")) return System.getenv("ProgramFiles(x86)") == null ? null : new File(System.getenv("ProgramFiles(x86)"), rest);
        return new File(p);
    }

    static List<Client> find(Paths paths) {
        List<Client> out = new ArrayList<Client>();
        for (Known k : KNOWN) {
            Client c = new Client(k.name);
            Set<String> seen = new HashSet<String>();                 // per launcher: clients share the Minecraft folder
            for (String d : k.dirs) {
                if (d.startsWith("deep:")) { File dir = where(d.substring(5)); if (dir != null) deep(c.sources, seen, paths, dir, dir, 0); continue; }
                File dir = where(d);
                if (dir == null) continue;
                add(c.sources, seen, paths, dir, d.equals("minecraft") ? "Minecraft folder" : k.name + " folder");
                if (d.equals("minecraft")) for (File g : profileDirs(new File(dir, "launcher_profiles.json"))) add(c.sources, seen, paths, g, g.getName());
            }
            for (String r : k.roots) { File root = where(r); if (root != null) instancesIn(c.sources, seen, paths, root, null); }
            File program = program(k);
            c.installed = program != null;
            if (c.empty() && !c.installed) continue;
            if (!c.installed && onlyShared(c)) continue;             // a client that isn't here: the Minecraft tile has that folder
            c.on = !c.empty();
            c.icon = icon(paths, k.name, program);
            out.add(c);
        }
        return out;
    }

    private static boolean onlyShared(Client c) {
        for (Source s : c.sources) if (!s.label.equals("Minecraft folder")) return false;
        return true;
    }

    private static final Set<String> SKIP = new HashSet<String>(Arrays.asList("libraries", "assets", "natives", "jre", "runtime", "runtimes", "java",
            "cache", "logs", "crash-reports", "node_modules", "versions", "licenses", "textures", "screenshots", "mods", "config", "shaderpacks", "jdk"));

    /** Every game folder (one holding packs, worlds or a server list) inside a client's own folder, up to 4 levels down. */
    private static void deep(List<Source> out, Set<String> seen, Paths paths, File root, File dir, int depth) {
        if (new File(dir, "resourcepacks").isDirectory() || new File(dir, "saves").isDirectory() || new File(dir, "servers.dat").isFile()) {
            String rel = root.toURI().relativize(dir.toURI()).getPath().replaceAll("/$", "");
            add(out, seen, paths, dir, rel.isEmpty() ? root.getName() : rel.replace("/", " · "));
            return;
        }
        if (depth >= 4) return;
        File[] kids = dir.listFiles();
        if (kids == null) return;
        Arrays.sort(kids);
        for (File k : kids) if (k.isDirectory() && !SKIP.contains(k.getName().toLowerCase(Locale.ROOT)) && !java.nio.file.Files.isSymbolicLink(k.toPath()))
            deep(out, seen, paths, root, k, depth + 1);
    }

    /** The installed app or program, or null. */
    private static File program(Known k) {
        if (Platform.isMac()) {
            for (String app : k.apps) for (File dir : new File[]{new File("/Applications"), new File(System.getProperty("user.home"), "Applications")}) {
                File f = new File(dir, app);
                if (f.isDirectory()) return f;
            }
        } else if (Platform.isWindows()) {
            for (String e : k.exes) { File f = where(e); if (f != null && f.isFile()) return f; }
        }
        return null;
    }

    /** A folder the user picked: a game folder itself, or a folder of instances. */
    static Client folder(Paths paths, File dir) {
        Client c = new Client(dir.getName());
        Set<String> seen = new HashSet<String>();
        add(c.sources, seen, paths, dir, dir.getName());
        if (c.empty()) {
            instancesIn(c.sources, seen, paths, dir, null);
            for (String sub : new String[]{"instances", "Instances", "profiles", "clusters"}) instancesIn(c.sources, seen, paths, new File(dir, sub), null);
        }
        return c;
    }

    private static void instancesIn(List<Source> out, Set<String> seen, Paths paths, File root, String label) {
        File[] kids = root.listFiles();
        if (kids == null) return;
        Arrays.sort(kids);
        for (File k : kids) if (k.isDirectory() && !k.getName().startsWith(".")) add(out, seen, paths, gameDir(k), label == null ? k.getName() : label + " · " + k.getName());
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

    static Result run(Paths paths, Map<String, Instance> byVersion, List<Instance> all, List<Source> sources, Set<String> off,
                      boolean packs, boolean servers, boolean worlds, Progress progress) throws IOException {
        Result r = new Result();
        r.imported = new File(paths.base, "Imported");
        Set<String> donePacks = new HashSet<String>(), doneWorlds = new HashSet<String>();
        long total = 0;
        for (Source s : sources) {
            if (packs) for (Pack p : s.packs) if (!off.contains(p.key()) && donePacks.add(p.key())) total += p.size;
            if (worlds) for (World w : s.worlds) if (!off.contains(w.key()) && doneWorlds.add(w.key())) total += w.size;
        }
        donePacks.clear();
        doneWorlds.clear();
        long[] done = {0};
        for (Source s : sources) {
            if (packs) for (Pack p : s.packs) {
                if (off.contains(p.key()) || !donePacks.add(p.key())) continue;
                String to = target(p.version, byVersion.keySet(), false);
                File dir = to != null ? new File(byVersion.get(to).dir, "resourcepacks") : new File(r.imported, "Resource packs/" + folderName(p.version));
                File dest = new File(dir, p.file.getName());
                if (dest.exists()) { r.skipped++; done[0] += p.size; continue; }
                progress.at(p.file.getName(), done[0], total);
                copy(p.file, dest, done, total, progress, p.file.getName());
                if (to != null) r.packs++; else r.packsKept++;
            }
            if (worlds) for (World w : s.worlds) {
                if (off.contains(w.key()) || !doneWorlds.add(w.key())) continue;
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
            for (Source s : sources) for (Server v : s.servers) if (!off.contains(v.key()) && ips.add(v.ip)) list.add(v);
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

    // ------------------------------------------------------------------ app icons

    /** The launcher's own icon, cached as a PNG; null if it can't be read (the tile then shows its first letter). */
    static BufferedImage icon(Paths paths, String name, File program) {
        if (program == null) return null;
        File dir = new File(paths.base, "cache/app-icons"), png = new File(dir, name.replaceAll("[^A-Za-z0-9]", "") + ".png");
        try {
            if (png.isFile() && png.lastModified() >= program.lastModified()) return javax.imageio.ImageIO.read(png);
            dir.mkdirs();
            if (Platform.isMac()) {
                File res = new File(program, "Contents/Resources");
                String file = runFor(new File(program, "Contents/Info.plist"), "/usr/bin/plutil", "-extract", "CFBundleIconFile", "raw", "-o", "-",
                        new File(program, "Contents/Info.plist").getPath());
                File icns = file == null ? null : new File(res, file.trim().endsWith(".icns") ? file.trim() : file.trim() + ".icns");
                if (icns != null && icns.isFile()) runFor(null, "/usr/bin/sips", "-s", "format", "png", "-Z", "128", icns.getPath(), "--out", png.getPath());
                if (!png.isFile()) {                         // icons kept only in an asset catalogue: Quick Look draws them
                    runFor(null, "/usr/bin/qlmanage", "-t", "-s", "128", "-o", dir.getPath(), program.getPath());
                    File ql = new File(dir, program.getName() + ".png");
                    if (ql.isFile()) ql.renameTo(png);
                }
                return png.isFile() ? javax.imageio.ImageIO.read(png) : null;
            }
            if (Platform.isWindows()) {
                Object fsv = javax.swing.filechooser.FileSystemView.getFileSystemView();
                Icon ic;
                try { ic = (Icon) fsv.getClass().getMethod("getSystemIcon", File.class, int.class, int.class).invoke(fsv, program, 64, 64); }   // Java 17+
                catch (ReflectiveOperationException e) { ic = javax.swing.filechooser.FileSystemView.getFileSystemView().getSystemIcon(program); }
                if (ic == null) return null;
                BufferedImage img = new BufferedImage(ic.getIconWidth(), ic.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = img.createGraphics();
                ic.paintIcon(null, g, 0, 0);
                g.dispose();
                javax.imageio.ImageIO.write(img, "png", png);
                return img;
            }
        } catch (Exception ignored) {}
        return null;
    }

    /** Runs a small system tool (ended with the launcher, at most 10 s) and returns what it printed. */
    private static String runFor(File unused, String... cmd) {
        try {
            Process p = com.sunclient.net.NoLeftovers.helper(new ProcessBuilder(cmd).redirectErrorStream(true).start());
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            InputStream in = p.getInputStream();
            try { Http.copy(in, b); } finally { in.close(); }
            if (!p.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) { p.destroy(); return null; }
            return p.exitValue() == 0 ? new String(b.toByteArray(), "UTF-8") : null;
        } catch (Exception e) { return null; }
    }

    // ------------------------------------------------------------------ in the launcher

    /** First start: look around, and ask once if there's anything to bring. {@code after} runs either way. */
    static void offer(final LauncherWindow app, final Runnable after) {
        final List<List<Client>> found = new ArrayList<List<Client>>();
        app.job(() -> found.add(find(app.paths)), e -> {
            List<Client> list = found.isEmpty() ? Collections.<Client>emptyList() : found.get(0);
            boolean any = false;
            for (Client c : list) any |= !c.empty();
            app.settings.migrateAsked = true;
            app.settings.save();
            if (any && app.frame != null) new Dialog(app, list, true).show();
            if (after != null) after.run();
        });
    }

    /** Settings → Bring over: look, then show what's there (or a way to pick a folder). */
    static void open(final LauncherWindow app) {
        app.setStatus("Looking for other launchers…", Ui.MUTED);
        final List<List<Client>> found = new ArrayList<List<Client>>();
        app.job(() -> found.add(find(app.paths)), e -> {
            app.setStatus("", Ui.MUTED);
            new Dialog(app, found.isEmpty() ? new ArrayList<Client>() : found.get(0), false).show();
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

    /** The launcher tiles: icon, name, what it has, selected or not. */
    private static final class Tile extends JComponent {
        final Client c;
        final Runnable changed;
        boolean hover;
        Tile(Client c, Runnable changed) {
            this.c = c;
            this.changed = changed;
            setPreferredSize(new Dimension(150, 112));
            setCursor(Cursor.getPredefinedCursor(c.empty() ? Cursor.DEFAULT_CURSOR : Cursor.HAND_CURSOR));
            setToolTipText(c.empty() ? "Nothing to bring over from " + c.name : null);
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override public void mouseEntered(java.awt.event.MouseEvent e) { hover = true; repaint(); }
                @Override public void mouseExited(java.awt.event.MouseEvent e) { hover = false; repaint(); }
                @Override public void mouseClicked(java.awt.event.MouseEvent e) { if (!Tile.this.c.empty()) { Tile.this.c.on = !Tile.this.c.on; changed.run(); } }
            });
        }

        @Override protected void paintComponent(Graphics g) {
            Graphics2D g2 = Ui.smooth(g);
            int w = getWidth(), h = getHeight();
            boolean on = c.on && !c.empty();
            g2.setColor(on ? Ui.alpha(Ui.ACCENT, 34) : hover && !c.empty() ? Ui.SURFACE_2 : Ui.SURFACE);
            g2.fill(Ui.rr(0.5, 0.5, w - 1, h - 1, 12));
            g2.setColor(on ? Ui.ACCENT : Ui.BORDER_STRONG);
            g2.setStroke(new BasicStroke(on ? 2f : 1f));
            g2.draw(Ui.rr(1, 1, w - 2, h - 2, 12));
            Composite keep = g2.getComposite();
            if (c.empty()) g2.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.45f));
            int s = 44, ix = (w - s) / 2, iy = 12;
            if (c.icon != null) {
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                g2.drawImage(c.icon, ix, iy, s, s, null);
            } else {
                g2.setColor(Ui.alpha(Ui.TEXT, 30));
                g2.fill(Ui.rr(ix, iy, s, s, 10));
                g2.setColor(Ui.TEXT);
                g2.setFont(Ui.font(Ui.BOLD, 20f));
                String l = c.name.substring(0, 1).toUpperCase(Locale.ROOT);
                FontMetrics fm = g2.getFontMetrics();
                g2.drawString(l, ix + (s - fm.stringWidth(l)) / 2, iy + (s + fm.getAscent() - fm.getDescent()) / 2);
            }
            g2.setFont(Ui.font(Ui.SEMIBOLD, 13f));
            FontMetrics fm = g2.getFontMetrics();
            g2.setColor(Ui.TEXT);
            g2.drawString(fit(c.name, fm, w - 16), (w - fm.stringWidth(fit(c.name, fm, w - 16))) / 2, iy + s + 20);
            g2.setFont(Ui.font(Ui.REGULAR, 11f));
            fm = g2.getFontMetrics();
            List<String> bits = new ArrayList<String>();
            if (c.packs() > 0) bits.add(c.packs() + " packs");
            if (c.worlds() > 0) bits.add(c.worlds() + " worlds");
            if (c.servers() > 0) bits.add(c.servers() + " servers");
            String d = c.empty() ? "Nothing found" : String.join(" · ", bits);
            g2.setColor(Ui.MUTED);
            d = fit(d, fm, w - 12);
            g2.drawString(d, (w - fm.stringWidth(d)) / 2, iy + s + 37);
            g2.setComposite(keep);
            if (on) {                                        // tick in the corner
                g2.setColor(Ui.ACCENT);
                g2.fill(new java.awt.geom.Ellipse2D.Double(w - 26, 8, 18, 18));
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                java.awt.geom.Path2D t = new java.awt.geom.Path2D.Double();
                t.moveTo(w - 21.5, 17); t.lineTo(w - 18.5, 20); t.lineTo(w - 12.5, 13.5);
                g2.draw(t);
            }
            g2.dispose();
        }

        private static String fit(String s, FontMetrics fm, int w) {
            if (fm.stringWidth(s) <= w) return s;
            while (s.length() > 1 && fm.stringWidth(s + "…") > w) s = s.substring(0, s.length() - 1);
            return s + "…";
        }
    }

    /** Test hook: the dialog that's open. */
    static volatile Dialog shown;

    /** Design check: opens the dialog over the window, saves it (also with the list open) as PNGs, closes it. */
    static void shots(final LauncherWindow app, final File dir) throws Exception {
        final List<Client> list = find(app.paths);
        SwingUtilities.invokeLater(() -> new Dialog(app, list, true).show());
        Thread.sleep(1500);
        for (int k = 0; k < 2; k++) {
            final int kk = k;
            SwingUtilities.invokeAndWait(() -> {
                Dialog dl = shown;
                if (kk == 1) { dl.picking = true; dl.rebuild(); }
                dl.d.validate();
                JComponent c = (JComponent) dl.d.getContentPane();
                BufferedImage img = new BufferedImage(c.getWidth() * 2, c.getHeight() * 2, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = img.createGraphics();
                g.scale(2, 2);
                c.paint(g);
                g.dispose();
                try { javax.imageio.ImageIO.write(img, "png", new File(dir, "migrate-" + kk + ".png")); } catch (IOException e) { throw new RuntimeException(e); }
            });
            Thread.sleep(400);
        }
        SwingUtilities.invokeAndWait(() -> shown.d.dispose());
    }

    private static final class Dialog {
        final LauncherWindow app;
        final List<Client> clients;
        final boolean first;
        final Map<String, Instance> targets;
        final Set<String> off = new HashSet<String>();
        boolean packs = true, servers = true, worlds = true, go, picking;
        int listH = 230;
        JDialog d;
        Ui.Card card;

        Dialog(LauncherWindow app, List<Client> clients, boolean first) {
            this.app = app;
            this.clients = new ArrayList<Client>(clients);
            this.first = first;
            this.targets = targets(app);
        }

        void show() {
            shown = this;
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

        List<Source> chosen() {
            List<Source> l = new ArrayList<Source>();
            Set<String> dirs = new HashSet<String>();
            for (Client c : clients) if (c.on) for (Source s : c.sources) if (dirs.add(s.dir.getAbsolutePath())) l.add(s);
            return l;
        }

        void build() {
            card.removeAll();
            final int w = 560, inner = w - 48;
            Ui.Col col = new Ui.Col(0, 22, 24, 20, 24);
            col.add(new Ui.Para(first ? "Coming from another launcher?" : "Bring over from other launchers", Ui.font(Ui.BOLD, 18f), Ui.TEXT, 0, inner));
            col.add(Ui.gap(8));
            col.add(new Ui.Para(clients.isEmpty()
                    ? "No other launchers found on this computer. If yours keeps its files somewhere else, choose its folder."
                    : "Pick the launchers to bring your resource packs, servers and worlds from. Everything is copied: nothing changes there. "
                    + "Packs and worlds go to the instance for their Minecraft version.", Ui.font(Ui.REGULAR, 13.5f), Ui.MUTED, 0, inner));
            if (!clients.isEmpty()) {
                col.add(Ui.gap(16));
                JPanel grid = new JPanel(new GridLayout(0, 3, 8, 8));
                grid.setOpaque(false);
                for (Client c : clients) grid.add(new Tile(c, this::rebuild));
                grid.setSize(inner, 10);
                col.add(grid);

                Set<String> pk = new HashSet<String>(), wk = new HashSet<String>(), sk = new HashSet<String>();
                long wsize = 0, psize = 0;
                for (Source s : chosen()) {
                    for (Pack p : s.packs) if (!off.contains(p.key()) && pk.add(p.key())) psize += p.size;
                    for (World x : s.worlds) if (!off.contains(x.key()) && wk.add(x.key())) wsize += x.size;
                    for (Server v : s.servers) if (!off.contains(v.key())) sk.add(v.key());
                }
                col.add(Ui.gap(16));
                col.add(kind("Resource packs", pk.size() + (pk.isEmpty() ? "" : " · " + bytes(psize)), packs, v -> packs = v));
                col.add(Ui.gap(6));
                col.add(kind("Server list", sk.size() + " servers, added to every instance", servers, v -> servers = v));
                col.add(Ui.gap(6));
                col.add(kind("Worlds", wk.size() + (wk.isEmpty() ? "" : " · " + bytes(wsize)), worlds, v -> worlds = v));
                if (!chosen().isEmpty()) {
                    col.add(Ui.gap(10));
                    Ui.Row more = new Ui.Row(8);
                    more.add(new Ui.Button(picking ? "Hide the list" : "Choose one by one…", null, Ui.Button.GHOST, 30, () -> { picking = !picking; listH = 230; rebuild(); }));
                    more.add(Ui.flex(Ui.space(1, 1)));
                    col.add(more);
                    if (picking) {
                        col.add(Ui.gap(6));
                        JScrollPane sp = Ui.scroll(items(inner - 14));
                        sp.setPreferredSize(new Dimension(inner, listH));
                        col.add(sp);
                    }
                }
            }
            col.add(Ui.gap(20));
            Ui.Row buttons = new Ui.Row(8);
            buttons.add(new Ui.Button("Choose a folder…", Icons.FOLDER.size(15), Ui.Button.GHOST, 34, () -> pickFolder()));
            buttons.add(Ui.flex(Ui.space(1, 1)));
            buttons.add(new Ui.Button(first ? "Not now" : "Close", null, Ui.Button.GHOST, 34, () -> d.dispose()));
            if (!chosen().isEmpty() && (packs || servers || worlds))
                buttons.add(new Ui.Button("Bring it over", null, Ui.Button.PRIMARY, 34, () -> { go = true; d.dispose(); }));
            col.add(buttons);
            card.add(col);
            col.setSize(w, 10);
            int max = Math.max(app.frame.getHeight(), 520) - 40, pref = col.getPreferredSize().height;
            if (picking && pref > max && listH > 110) { listH = Math.max(110, listH - (pref - max)); build(); return; }   // the list gives way, the buttons stay
            d.setSize(w, Math.min(pref, max));
            card.revalidate();
            card.repaint();
        }

        /** Every pack, world and server of the chosen launchers, each with its own switch and where it goes. */
        JComponent items(int width) {
            Ui.Col list = new Ui.Col(4);
            Set<String> shown = new HashSet<String>();
            if (packs) {
                list.add(Ui.label("RESOURCE PACKS", Ui.BOLD, 11f, Ui.MUTED));
                for (Source s : chosen()) for (Pack p : s.packs) if (shown.add(p.key())) list.add(item(p.key(), strip(p.file.getName()), p.version.equals("26") ? "26.x" : p.version, goesTo(p.version, false), p.size));
                list.add(Ui.gap(8));
            }
            if (worlds) {
                list.add(Ui.label("WORLDS", Ui.BOLD, 11f, Ui.MUTED));
                for (Source s : chosen()) for (World x : s.worlds) if (shown.add(x.key())) list.add(item(x.key(), x.dir.getName(), x.version == null ? "snapshot" : x.version, goesTo(x.version, true), x.size));
                list.add(Ui.gap(8));
            }
            if (servers) {
                list.add(Ui.label("SERVERS", Ui.BOLD, 11f, Ui.MUTED));
                for (Source s : chosen()) for (Server v : s.servers) if (shown.add(v.key())) list.add(item(v.key(), v.name(), v.ip, "every instance", -1));
            }
            list.setSize(width, 10);
            return list;
        }

        JComponent item(final String key, String name, String version, String to, long size) {
            Ui.Row row = new Ui.Row(10);
            row.add(new Ui.Toggle(!off.contains(key), v -> { if (v) off.remove(key); else off.add(key); refreshCounts(); }));
            row.add(Ui.flex(Ui.label(name, Ui.MEDIUM, 13f, Ui.TEXT)));
            row.add(Ui.caption(version + "  →  " + to + (size >= 0 ? "  ·  " + bytes(size) : "")));
            return row;
        }

        /** The counts change; the list keeps its scroll position. */
        void refreshCounts() {
            JScrollPane sp = find(card, JScrollPane.class);
            int y = sp == null ? 0 : sp.getVerticalScrollBar().getValue();
            rebuild();
            final JScrollPane now = find(card, JScrollPane.class);
            if (now != null) SwingUtilities.invokeLater(() -> now.getVerticalScrollBar().setValue(y));
        }

        String goesTo(String version, boolean world) {
            String t = target(version, targets.keySet(), world);
            return t != null ? targets.get(t).name + " (" + t + ")" : "Imported/" + folderName(version);
        }

        private String strip(String n) {
            n = n.replaceAll("\u00a7.", "").trim();                 // colour codes in pack names
            return n.toLowerCase(Locale.ROOT).endsWith(".zip") ? n.substring(0, n.length() - 4) : n;
        }

        void rebuild() {
            Point at = d.getLocation();
            int old = d.getHeight();
            build();
            d.setLocation(at.x, Math.max(20, at.y + (old - d.getHeight()) / 2));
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
            Client more = folder(app.paths, dir);
            if (more.empty()) {
                Dialogs.choose(app.frame, "Nothing to bring over there", "That folder has no resource packs, worlds or servers.dat. Pick the folder that holds "
                        + "\"resourcepacks\" and \"saves\", or a launcher's instances folder.", "OK", null);
                return;
            }
            more.icon = null;
            clients.add(more);
            rebuild();
        }

        void start() {
            if (GameSession.open(app.paths) || app.running) {
                Dialogs.choose(app.frame, "Close the game first", "Minecraft keeps its server list in memory and would save over the new one. "
                        + "Close the game, then bring your things over from Settings.", "OK", null);
                return;
            }
            final List<Instance> all = app.instances.all();
            final List<Source> from = chosen();
            final Result[] res = new Result[1];
            app.job(() -> res[0] = run(app.paths, targets, all, from, off, packs, servers, worlds, (what, done, total) ->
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

    @SuppressWarnings("unchecked")
    private static <T extends Component> T find(Container c, Class<T> type) {
        for (Component k : c.getComponents()) {
            if (type.isInstance(k)) return (T) k;
            if (k instanceof Container) { T t = find((Container) k, type); if (t != null) return t; }
        }
        return null;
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
