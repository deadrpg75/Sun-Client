package com.sunclient.launcher;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * The launcher's Modrinth / CurseForge code for the running game: the Sun Client mod loads this launcher jar in its own
 * class loader (net/Browse) and calls these methods by name, so only JDK types go in and out. Everything blocks: call it
 * from a worker thread.
 */
public final class GameBrowser {
    private GameBrowser() {}

    private static Paths paths;
    private static Instance instance;

    /** Points the browser at the instance being played. */
    public static synchronized void open(String dataFolder, String instanceId) throws IOException {
        paths = new Paths(new File(dataFolder));
        File dir = new File(paths.instances, instanceId);
        if (!new File(dir, "instance.json").isFile()) throw new IOException("This game wasn't started from a Sun Client instance");
        instance = Instance.load(dir);
        Ui.Images.cacheDir = paths.cache;
        Properties p = new Properties();
        File f = new File(paths.base, "launcher.properties");
        if (f.isFile()) { InputStream in = new FileInputStream(f); try { p.load(in); } finally { in.close(); } }
        CurseForge.apiKey = p.getProperty("curseforgeKey", "");
    }

    /** "Fabric 26.4", for the page's subtitle. */
    public static String target() { return instance.browse().label(); }

    /** Why this kind can't be browsed on the source, or null if it can. */
    public static String unavailable(String kind, boolean curseforge) {
        String why = Modrinth.Kind.of(kind).unavailable(curseforge, instance.browse());
        if (why == null && curseforge && !CurseForge.ready()) why = "Add your CurseForge API key in the launcher's Settings to browse CurseForge.";
        return why;
    }

    /** The list being scrolled: what fits this version and loader first, then (for a typed search) everything else. */
    private static final class Listing {
        int off, others = -1, total = -1, othersTotal = -1;
        final Set<String> seen = new HashSet<String>();
        /** Listed for this version, but only with another loader: shown after everything that fits. */
        final List<Modrinth.Project> late = new ArrayList<Modrinth.Project>();
        boolean end;
    }
    private static Listing listing = new Listing();
    private static final ExecutorService CHECKS = Executors.newFixedThreadPool(8, r -> { Thread t = new Thread(r, "Sun Client browse check"); t.setDaemon(true); return t; });

    /** One page of results; the first entry holds only "more". {@code fresh} starts the list again. */
    public static synchronized List<Map<String, Object>> search(String kind, boolean curseforge, String query, int sort, boolean fresh, int limit) throws Exception {
        Modrinth.Kind k = Modrinth.Kind.of(kind);
        if (fresh) { listing = new Listing(); instance.syncContent(); }
        Listing l = listing;
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        out.add(new HashMap<String, Object>());
        while (out.size() < limit / 2 && !l.end) {
            if (l.others < 0) {
                if (l.total < 0 || l.off < l.total) {
                    Modrinth.Page page = page(k, curseforge, query, sort, l.off, limit, instance.browse());
                    if (l.off == 0 && page.hits.size() < 6) {        // a search that finds little usually missed the obvious one
                        Modrinth.Page words = byWords(k, curseforge, query, sort);
                        words.hits.addAll(page.hits);
                        words.total = Math.max(words.hits.size(), page.total);
                        page = words;
                    }
                    l.total = page.hits.isEmpty() ? 0 : page.total;
                    l.off += limit;
                    boolean[] fits = fits(page.hits, k);
                    for (int i = 0; i < fits.length; i++) {
                        Modrinth.Project p = page.hits.get(i);
                        if (!l.seen.add(p.id)) continue;
                        if (fits[i]) out.add(entry(p, k, true)); else l.late.add(p);
                    }
                    continue;
                }
                for (Modrinth.Project p : l.late) out.add(entry(p, k, false));
                l.others = 0;
                if (query == null || query.trim().isEmpty()) l.end = true;
            } else if (l.others < 60 && (l.othersTotal < 0 || l.others < l.othersTotal)) {
                Modrinth.Page page = page(k, curseforge, query, sort, l.others, limit, null);
                l.othersTotal = page.hits.isEmpty() ? 0 : page.total;
                l.others += limit;
                for (Modrinth.Project p : page.hits) if (l.seen.add(p.id)) out.add(entry(p, k, false));
            } else l.end = true;
        }
        out.get(0).put("more", !l.end);
        return out;
    }

    private static Modrinth.Page page(Modrinth.Kind k, boolean curseforge, String query, int sort, int offset, int limit, GameVersion v) throws IOException {
        return curseforge ? CurseForge.search(query, k, CurseForge.SORTS[sort], offset, limit, v) : Modrinth.search(query, k, Modrinth.SORTS[sort], offset, limit, v);
    }

    /** The sites want whole words ("xaero minimap" misses "Xaero's Minimap"): asks for the last word and keeps what has the others too. */
    private static Modrinth.Page byWords(Modrinth.Kind k, boolean curseforge, String query, int sort) throws IOException {
        Modrinth.Page out = new Modrinth.Page();
        String[] words = query == null ? new String[0] : query.trim().toLowerCase(Locale.ROOT).split("\\s+");
        if (words.length < 2) return out;
        for (int w = words.length - 1; w >= 0 && out.hits.isEmpty(); w--)
            for (Modrinth.Project p : page(k, curseforge, words[w], sort, 0, 50, instance.browse()).hits) {
                String name = (p.title + " " + p.slug).toLowerCase(Locale.ROOT);
                boolean all = true;
                for (String o : words) all &= name.contains(o);
                if (all) out.hits.add(p);
            }
        out.total = out.hits.size();
        return out;
    }

    /**
     * The sites match version and loader separately (a mod with a Forge 1.12 file and a Fabric 1.8.9 file is "Forge" and
     * "1.8.9"), so each mod is asked for a file that is both. Unknown (offline, busy) counts as fitting.
     */
    private static boolean[] fits(List<Modrinth.Project> hits, final Modrinth.Kind k) throws InterruptedException {
        boolean[] out = new boolean[hits.size()];
        Arrays.fill(out, true);
        if (!k.forgeOnly()) return out;
        List<Callable<Boolean>> asks = new ArrayList<Callable<Boolean>>();
        for (final Modrinth.Project p : hits) asks.add(() -> !Modrinth.versions(p, instance.browse()).isEmpty());
        List<Future<Boolean>> got = CHECKS.invokeAll(asks, 8, TimeUnit.SECONDS);
        for (int i = 0; i < out.length; i++) try { out[i] = got.get(i).get(); } catch (ExecutionException e) { out[i] = true; } catch (CancellationException e) { out[i] = true; }
        return out;
    }

    private static Map<String, Object> entry(Modrinth.Project p, Modrinth.Kind k, boolean fits) {
        Map<String, Object> m = new HashMap<String, Object>();
        m.put("id", p.id); m.put("slug", p.slug); m.put("title", p.title); m.put("description", p.description);
        m.put("author", p.author); m.put("icon", p.iconUrl); m.put("kind", k.id); m.put("source", p.source);
        m.put("downloads", Modrinth.compact(p.downloads)); m.put("url", p.url());
        m.put("fits", fits);
        boolean have = k != Modrinth.Kind.MODPACK && installed(p);
        m.put("installed", have);
        if (have) m.put("file", new File(instance.dir, instance.content.get(p.id).file).getPath());
        return m;
    }

    /** Maps are folders, everything else is a file. */
    private static boolean installed(Modrinth.Project p) {
        Instance.Content c = instance.content.get(p.id);
        return c != null && (instance.has(p.id) || new File(instance.dir, c.file).exists());
    }

    /**
     * Downloads a project (with its required mods) into this instance; a modpack becomes a new instance. Fills in
     * "file" (what was installed), "restart" (true when only a new start loads it) and "instance" (a modpack's id).
     * Returns what to tell the player.
     */
    public static synchronized String install(Map<String, Object> m, final Consumer<String> progress) throws Exception {
        Modrinth.Project p = new Modrinth.Project();
        p.id = (String) m.get("id"); p.slug = (String) m.get("slug"); p.title = (String) m.get("title");
        p.iconUrl = (String) m.get("icon"); p.kind = Modrinth.Kind.of((String) m.get("kind")); p.source = (String) m.get("source");
        final StringBuilder missing = new StringBuilder();
        Installer.Log log = new Installer.Log() { public void line(String s) {
            if (s.startsWith("Could not install dependency")) missing.append(s);
            progress.accept(s.trim());
        } };
        if (p.kind == Modrinth.Kind.MODPACK) {
            Instances all = new Instances(paths);
            Instance made = p.curseforge() ? CurseForge.installModpack(p, all, paths, log, instance.browse())
                    : Modrinth.installModpack(p, all, paths, log, instance.browse());
            m.put("instance", made.id);
            return made.name + " is ready as a new instance.";
        }
        instance.syncContent();
        if (p.curseforge()) CurseForge.install(p, instance, log); else Modrinth.install(p, instance, log);
        Instance.Content c = instance.content.get(p.id);
        if (c != null) m.put("file", new File(instance.dir, c.file).getPath());
        switch (p.kind) {
            case MOD: m.put("restart", true); return p.title + " is installed. Mods load when the game starts."
                    + (missing.length() == 0 ? "" : " Something it needs couldn't be downloaded, so the game may not start with it.");
            case SHADER: return shader(p.title, new File(instance.dir, c.file), log);
            default: return p.title + " is installed.";
        }
    }

    /** A shader pack needs Iris (OptiFine on 1.8.9). Gets it when it's missing and picks the pack for the next start. */
    private static String shader(String title, File pack, Installer.Log log) throws IOException {
        if (instance.modern()) {
            if (!hasMod("iris")) { log.line("Shaders need Iris, installing it too\u2026"); Modrinth.install(Modrinth.project("iris"), instance, log); }
            set(new File(instance.dir, "config/iris.properties"), '=', "enableShaders", "true", "shaderPack", pack.getName());
        } else {
            if (!hasMod("optifine")) {
                File jar = Addons.downloadedOptifine();
                if (jar == null) return title + " is saved, but shaders on 1.8.9 need OptiFine. Press Install OptiFine in the launcher, then play again.";
                Addons.installOptifine(instance, jar);
            }
            set(new File(instance.dir, "optionsshaders.txt"), '=', "shaderPack", pack.getName());
            set(new File(instance.dir, "optionsof.txt"), ':', "ofFastRender", "false", "ofAaLevel", "0", "ofAfLevel", "1");   // OptiFine refuses shaders with any of them on
        }
        return title + " is installed.";
    }

    private static boolean hasMod(String name) {
        for (File f : instance.modFiles()) if (!Instance.isDisabled(f) && f.getName().toLowerCase(Locale.ROOT).startsWith(name)) return true;
        return false;
    }

    /** Changes these keys in a settings file and leaves every other line alone. */
    private static void set(File f, char sep, String... pairs) throws IOException {
        List<String> lines = f.isFile() ? new ArrayList<String>(java.nio.file.Files.readAllLines(f.toPath(), java.nio.charset.StandardCharsets.UTF_8)) : new ArrayList<String>();
        for (int i = 0; i < pairs.length; i += 2) {
            String key = pairs[i] + sep;
            for (Iterator<String> it = lines.iterator(); it.hasNext(); ) if (it.next().replace(" ", "").startsWith(key)) it.remove();
            lines.add(key + pairs[i + 1]);
        }
        f.getParentFile().mkdirs();
        java.nio.file.Files.write(f.toPath(), lines, java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Leaves a note for the launcher: once this game has closed, start this instance (null = the one playing) again. */
    public static void restart(String instanceId, String server, String world) throws IOException {
        Restart.ask(paths, instanceId != null ? instanceId : instance.id, server, world);
    }

    /** The icon as {width, height, ARGB...} with rounded corners, or null. */
    public static int[] icon(String url, int px) throws Exception {
        BufferedImage src = url == null || url.isEmpty() ? null : Ui.Images.load(url);
        if (src == null) return null;
        BufferedImage img = Ui.Images.cover(src, px, px);
        int[] out = new int[2 + px * px];
        out[0] = out[1] = px;
        img.getRGB(0, 0, px, px, out, 2, px);
        double r = px * 0.2;
        for (int y = 0; y < px; y++) for (int x = 0; x < px; x++) {
            double dx = Math.max(0, Math.max(r - x - 0.5, x + 0.5 - (px - r))), dy = Math.max(0, Math.max(r - y - 0.5, y + 0.5 - (px - r)));
            double cover = Math.max(0, Math.min(1, r - Math.sqrt(dx * dx + dy * dy) + 0.5));
            if (cover < 1) { int i = 2 + y * px + x, c = out[i]; out[i] = ((int) ((c >>> 24) * cover) << 24) | (c & 0xFFFFFF); }
        }
        return out;
    }
}
