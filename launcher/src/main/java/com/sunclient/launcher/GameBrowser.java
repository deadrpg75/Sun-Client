package com.sunclient.launcher;

import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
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

    /** One page of results; the first entry holds only "total". */
    public static List<Map<String, Object>> search(String kind, boolean curseforge, String query, int sort, int offset, int limit) throws IOException {
        Modrinth.Kind k = Modrinth.Kind.of(kind);
        GameVersion v = instance.browse();
        Modrinth.Page page = curseforge ? CurseForge.search(query, k, CurseForge.SORTS[sort], offset, limit, v)
                : Modrinth.search(query, k, Modrinth.SORTS[sort], offset, limit, v);
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        Map<String, Object> head = new HashMap<String, Object>();
        head.put("total", page.total);
        out.add(head);
        for (Modrinth.Project p : page.hits) {
            Map<String, Object> m = new HashMap<String, Object>();
            m.put("id", p.id); m.put("slug", p.slug); m.put("title", p.title); m.put("description", p.description);
            m.put("author", p.author); m.put("icon", p.iconUrl); m.put("kind", k.id); m.put("source", p.source);
            m.put("downloads", Modrinth.compact(p.downloads)); m.put("url", p.url());
            m.put("installed", k != Modrinth.Kind.MODPACK && installed(p));
            out.add(m);
        }
        return out;
    }

    /** Maps are folders, everything else is a file. */
    private static boolean installed(Modrinth.Project p) {
        Instance.Content c = instance.content.get(p.id);
        return c != null && (instance.has(p.id) || new File(instance.dir, c.file).exists());
    }

    /** Downloads a project (with its required mods) into this instance; a modpack becomes a new instance. Returns what to tell the player. */
    public static String install(Map<String, Object> m, final Consumer<String> progress) throws Exception {
        Modrinth.Project p = new Modrinth.Project();
        p.id = (String) m.get("id"); p.slug = (String) m.get("slug"); p.title = (String) m.get("title");
        p.iconUrl = (String) m.get("icon"); p.kind = Modrinth.Kind.of((String) m.get("kind")); p.source = (String) m.get("source");
        Installer.Log log = new Installer.Log() { public void line(String s) { progress.accept(s.trim()); } };
        if (p.kind == Modrinth.Kind.MODPACK) {
            Instances all = new Instances(paths);
            Instance made = p.curseforge() ? CurseForge.installModpack(p, all, paths, log, instance.browse())
                    : Modrinth.installModpack(p, all, paths, log, instance.browse());
            return made.name + " is ready as a new instance in the launcher.";
        }
        instance.syncContent();
        if (p.curseforge()) CurseForge.install(p, instance, log); else Modrinth.install(p, instance, log);
        switch (p.kind) {
            case MOD: return p.title + " installed. Restart the game to use it.";
            case RESOURCEPACK: return p.title + " installed. Turn it on in Options, Resource Packs.";
            case SHADER: return p.title + " installed. Pick it in Video Settings, Shaders.";
            case WORLD: return p.title + " installed. It's in your singleplayer worlds.";
            default: return p.title + " saved. Add it to a world from the instance's datapacks folder.";
        }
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
