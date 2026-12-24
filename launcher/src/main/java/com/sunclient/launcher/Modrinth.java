package com.sunclient.launcher;

import java.io.*;
import java.net.URLEncoder;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Modrinth's public API (https://docs.modrinth.com/api/), limited to what runs on an instance's version:
 * Forge mods for 1.8.9 (OptiFine shaders), Fabric mods for 1.21.11 (Iris shaders, data packs), and resource packs.
 */
final class Modrinth {
    static final String API = System.getProperty("sun.modrinth.api", "https://api.modrinth.com/v2");   // property: tests
    static final String GAME_VERSION = GameVersion.LEGACY.id;

    enum Kind {
        MOD("mod", "Mods", "mods", "forge"),
        MODPACK("modpack", "Modpacks", null, "forge"),
        RESOURCEPACK("resourcepack", "Resource Packs", "resourcepacks", "minecraft"),
        SHADER("shader", "Shaders", "shaderpacks", "optifine"),          // OptiFine loads shaderpacks/ on 1.8.9
        WORLD("world", "Maps", "saves", null),                           // CurseForge "Worlds"; Modrinth has none
        DATAPACK("datapack", "Data Packs", "datapacks", null);           // Minecraft 1.13+ only

        /** Why this kind can't be browsed on a source, or null if it can. */
        String unavailable(boolean curseforge) { return unavailable(curseforge, GameVersion.LEGACY); }

        String unavailable(boolean curseforge, GameVersion v) {
            if ((this == MOD || this == SHADER) && v.vanilla())
                return "Vanilla " + v.id + " has no mod loader, so it can't load mods or shaders. Resource packs and maps work.";
            if (this == DATAPACK && !v.modern()) return "Data packs were added in Minecraft 1.13, so 1.8.9 can't load them. Use mods or resource packs instead.";
            if (this == WORLD && !curseforge) return "Modrinth doesn't host maps. Switch Source to CurseForge to find " + v.id + " maps.";
            return null;
        }

        /** Modrinth loader category for this kind on a version: forge / fabric for mods, optifine / iris for shaders. */
        String loader(GameVersion v) {
            if (this == MOD || this == MODPACK) return v.loaderKey;
            if (this == SHADER) return v.modern() ? "iris" : "optifine";
            return loader;
        }

        boolean forgeOnly() { return this == MOD || this == MODPACK; }

        final String id, label, folder, loader;
        Kind(String id, String label, String folder, String loader) {
            this.id = id; this.label = label; this.folder = folder; this.loader = loader;
        }

        static Kind of(String id) {
            for (Kind k : values()) if (k.id.equals(id)) return k;
            return MOD;
        }

        /** Modrinth URL path segment. */
        String page() { return id; }
    }

    static final String[] SORTS = {"relevance", "downloads", "follows", "newest", "updated"};
    static final String[] SORT_LABELS = {"Relevance", "Downloads", "Follows", "Newest", "Updated"};

    static final class Project {
        String id, slug, title, description, author, iconUrl;
        /** A wide picture for the card's banner (Modrinth's featured gallery image, CurseForge's first screenshot), or null. */
        String bannerUrl;
        /** The project's brand colour (RGB), 0 when unknown: the banner's colour when there's no picture. */
        int color;
        long downloads, follows;
        Kind kind;
        List<String> categories = new ArrayList<String>();
        /** "modrinth" or "curseforge". CurseForge ids are stored as "cf:<id>". */
        String source = "modrinth";
        String websiteUrl;

        boolean curseforge() { return "curseforge".equals(source); }

        String url() {
            if (curseforge()) return websiteUrl != null ? websiteUrl : "https://www.curseforge.com/minecraft";
            return "https://modrinth.com/" + kind.page() + "/" + (slug != null ? slug : id);
        }
    }

    /** One downloadable version of a project, from either source, for the version picker. */
    static final class Version {
        String id, name, type, date;
        /** release / beta / alpha, as shown: "" for a release. */
        String typeLabel() { return type == null || "release".equals(type) ? "" : Character.toUpperCase(type.charAt(0)) + type.substring(1); }
    }

    /**
     * Every version of the project that runs on {@code v} (its loader too, for mods and modpacks), newest first,
     * from whichever source the project came from. Cached for a few minutes so reopening the picker is instant.
     */
    static List<Version> versions(Project p, GameVersion v) throws IOException {
        String key = p.id + "|" + v.id + "|" + v.loaderKey + "|" + p.kind.id;
        synchronized (VERSION_CACHE) {
            Object[] hit = VERSION_CACHE.get(key);
            if (hit != null && System.currentTimeMillis() - (Long) hit[0] < 5 * 60_000L) {
                @SuppressWarnings("unchecked") List<Version> l = (List<Version>) hit[1];
                return l;
            }
        }
        List<Version> out = new ArrayList<Version>();
        if (p.curseforge()) out.addAll(CurseForge.versions(p.id, p.kind, v));
        else {
            for (Object o : listVersions(p.id, p.kind, v)) {
                Map<String, Object> m = Json.obj(o);
                Version ver = new Version();
                ver.id = Json.str(m.get("id"));
                ver.name = Json.str(m.get("version_number"));
                ver.type = Json.str(m.get("version_type"));
                String d = Json.str(m.get("date_published"));
                ver.date = d != null && d.length() >= 10 ? d.substring(0, 10) : "";
                out.add(ver);
            }
        }
        synchronized (VERSION_CACHE) { VERSION_CACHE.put(key, new Object[]{System.currentTimeMillis(), out}); }
        return out;
    }

    private static final Map<String, Object[]> VERSION_CACHE = new HashMap<String, Object[]>();

    static final class Page {
        final List<Project> hits = new ArrayList<Project>();
        int total;
    }

    private Modrinth() {}

    // ------------------------------------------------------------------ search

    static Page search(String query, Kind kind, String sort, int offset, int limit, GameVersion v) throws IOException {
        if (v != null && kind.unavailable(false, v) != null) throw new IOException(kind.unavailable(false, v));
        String facets = "[[\"project_type:" + kind.id + "\"]" + (v == null ? "" : ",[\"versions:" + v.id + "\"]")
                + (v != null && kind.forgeOnly() ? ",[\"categories:" + v.loaderKey + "\"]" : "")
                + (kind == Kind.MOD && (v == null || v.modern()) ? ",[\"client_side:required\",\"client_side:optional\"]" : "") + "]";
        String url = API + "/search?limit=" + limit + "&offset=" + offset
                + "&index=" + enc(sort) + "&facets=" + enc(facets)
                + (query == null || query.trim().isEmpty() ? "" : "&query=" + enc(query.trim()));
        Map<String, Object> res = Json.obj(Json.parse(Http.getString(url)));
        Page page = new Page();
        page.total = (int) Json.num(res.get("total_hits"));
        for (Object o : Json.arr(res.get("hits"))) {
            Map<String, Object> h = Json.obj(o);
            Project p = new Project();
            p.id = Json.str(h.get("project_id"));
            p.slug = Json.str(h.get("slug"));
            p.title = Json.str(h.get("title"));
            p.description = Json.str(h.get("description"));
            p.author = Json.str(h.get("author"));
            p.iconUrl = Json.str(h.get("icon_url"));
            p.bannerUrl = Json.str(h.get("featured_gallery"));
            if ((p.bannerUrl == null || p.bannerUrl.isEmpty()) && h.get("gallery") instanceof List && !((List<?>) h.get("gallery")).isEmpty())
                p.bannerUrl = Json.str(((List<?>) h.get("gallery")).get(0));
            if (h.get("color") instanceof Number) p.color = ((Number) h.get("color")).intValue();
            p.downloads = Json.num(h.get("downloads"));
            p.follows = Json.num(h.get("follows"));
            p.kind = Kind.of(Json.str(h.get("project_type")));
            for (Object c : Json.arr(h.get("display_categories"))) p.categories.add(Json.str(c));
            page.hits.add(p);
        }
        return page;
    }

    /** Looks up one project by id or slug. */
    static Project project(String idOrSlug) throws IOException {
        Map<String, Object> h = Json.obj(Json.parse(Http.getString(API + "/project/" + enc(idOrSlug))));
        Project p = new Project();
        p.id = Json.str(h.get("id"));
        p.slug = Json.str(h.get("slug"));
        p.title = Json.str(h.get("title"));
        p.description = Json.str(h.get("description"));
        p.iconUrl = Json.str(h.get("icon_url"));
        p.downloads = Json.num(h.get("downloads"));
        p.follows = Json.num(h.get("followers"));
        p.kind = Kind.of(Json.str(h.get("project_type")));
        for (Object c : Json.arr(h.get("categories"))) p.categories.add(Json.str(c));
        return p;
    }

    /** All versions of a project that support the version (and its loader, for mods and modpacks), newest first. */
    /**
     * Some mods are listed for a version but built for a newer Java than it runs on (1.8.9 uses Java 8), and one of them
     * stops the whole game from starting. Such a file is taken out again.
     */
    static void checkJava(String title, File jar, Instance instance) throws IOException {
        int most = GameVersion.of(instance.version).java + 44, needs = 0;               // class file version: Java 8 = 52
        java.util.zip.ZipFile z;
        try { z = new java.util.zip.ZipFile(jar); } catch (IOException e) { return; }   // not a jar we can judge
        try {
            for (Enumeration<? extends java.util.zip.ZipEntry> en = z.entries(); en.hasMoreElements() && needs == 0; ) {
                java.util.zip.ZipEntry f = en.nextElement();
                if (!f.getName().endsWith(".class") || f.getName().startsWith("META-INF/") || f.getName().endsWith("module-info.class")) continue;
                DataInputStream in = new DataInputStream(z.getInputStream(f));
                try { if (in.readInt() == 0xCAFEBABE) { in.readUnsignedShort(); needs = in.readUnsignedShort(); } } finally { in.close(); }
            }
        } finally { z.close(); }
        if (needs <= most) return;
        jar.delete();
        throw new IOException(title + " needs Java " + (needs - 44) + ", and Minecraft " + instance.version + " runs on Java " + (most - 44));
    }

    /** Mods made for several loaders list every loader's libraries: one with no file at all for this loader isn't missing. */
    private static boolean otherLoader(String projectId, IOException e, GameVersion v) {
        if (e.getMessage() == null || !e.getMessage().startsWith("No ")) return false;
        try {
            return Json.arr(Json.parse(Http.getString(API + "/project/" + enc(projectId) + "/version?loaders=" + enc("[\"" + Kind.MOD.loader(v) + "\"]")))).isEmpty();
        } catch (IOException x) { return false; }
    }
    private static List<Object> listVersions(String projectId, Kind kind, GameVersion v) throws IOException {
        String url = API + "/project/" + enc(projectId) + "/version?game_versions=" + enc("[\"" + v.id + "\"]");
        String base = url;
        if (kind.forgeOnly() || kind == Kind.SHADER) url += "&loaders=" + enc("[\"" + kind.loader(v) + "\"]");
        if (kind == Kind.DATAPACK) url += "&loaders=" + enc("[\"datapack\"]");          // many also have a mod version, which isn't a data pack
        List<Object> versions = Json.arr(Json.parse(Http.getString(url)));
        if (versions.isEmpty() && kind == Kind.SHADER) versions = Json.arr(Json.parse(Http.getString(base)));   // Iris-format packs often work in OptiFine too
        return versions;
    }

    /** One version by id (a choice from the picker, or the exact version a dependency asks for). */
    static Map<String, Object> version(String versionId) throws IOException {
        return Json.obj(Json.parse(Http.getString(API + "/version/" + enc(versionId))));
    }

    /** Newest version of a project that supports the version (and its loader, for mods and modpacks). */
    static Map<String, Object> latestVersion(String projectId, Kind kind, GameVersion v) throws IOException {
        List<Object> versions = listVersions(projectId, kind, v);
        if (versions.isEmpty()) {
            throw new IOException("No " + (kind == Kind.RESOURCEPACK || kind == Kind.SHADER ? "" : v.loader + " ") + v.id + " version on Modrinth");
        }
        // Prefer a release over betas/alphas when one exists.
        for (Object o : versions) {
            Map<String, Object> ver = Json.obj(o);
            if ("release".equals(ver.get("version_type"))) return ver;
        }
        return Json.obj(versions.get(0));
    }

    static Map<String, Object> primaryFile(Map<String, Object> version) throws IOException {
        Map<String, Object> file = null;
        for (Object o : Json.arr(version.get("files"))) {
            Map<String, Object> f = Json.obj(o);
            if (file == null || Boolean.TRUE.equals(f.get("primary"))) file = f;
        }
        if (file == null) throw new IOException("This version has no downloadable file");
        return file;
    }

    // ------------------------------------------------------------------ install into an instance

    /** Installs a mod or resource pack (and, for mods, its required dependencies) into the instance. */
    static void install(Project p, Instance instance, Installer.Log log) throws IOException { install(p, instance, log, (String) null); }

    /** Same, with a version picked by the user (null = the newest that fits). */
    static void install(Project p, Instance instance, Installer.Log log, String versionId) throws IOException {
        if (p.kind == Kind.MODPACK) throw new IOException("Modpacks are installed as a new instance");
        install(p, instance, log, new HashSet<String>(), versionId);
        instance.pin(p.id, versionId != null);
    }

    private static void install(Project p, Instance instance, Installer.Log log, Set<String> seen, String versionId) throws IOException {
        if (!seen.add(p.id)) return;
        log.line("Looking up " + p.title + " on Modrinth…");
        Map<String, Object> version = versionId != null ? version(versionId) : latestVersion(p.id, p.kind, instance.browse());
        // what it needs comes first: a download cut short never leaves a mod that stops the game from starting
        if (p.kind == Kind.MOD) for (Object o : Json.arr(version.get("dependencies"))) {
            Map<String, Object> d = Json.obj(o);
            if (!"required".equals(d.get("dependency_type")) || d.get("project_id") == null) continue;
            String depId = Json.str(d.get("project_id"));
            // the author can pin the exact version it needs (Iris → a matching Sodium): use it rather than the newest
            String pinned = d.get("version_id") == null ? null : Json.str(d.get("version_id"));
            if (seen.contains(depId)) continue;
            if (instance.has(depId)) {
                Instance.Content have = instance.content.get(depId);
                if (pinned != null && have != null && have.versionId != null && !pinned.equals(have.versionId))
                    log.line("Note: " + p.title + " asks for a specific version of " + have.title + " (you have " + have.versionName
                            + "). If the game doesn't start, pick another version of " + have.title + " in Browse.");
                continue;
            }
            try {
                Project dep = project(depId);
                if (dep.kind != Kind.MOD) continue;
                log.line(p.title + " needs " + dep.title + ".");
                install(dep, instance, log, seen, pinned);
            } catch (IOException e) {
                if (otherLoader(depId, e, instance.browse())) continue;
                log.line("Could not install dependency " + depId + ": " + e.getMessage());
            }
        }
        Map<String, Object> file = primaryFile(version);
        String filename = new File(Json.str(file.get("filename"))).getName();
        File dir = new File(instance.dir, p.kind.folder);
        File dest = new File(dir, filename);
        Map<String, Object> hashes = Json.obj(file.get("hashes"));
        log.line("Downloading " + filename + " into " + instance.name + "…");
        Http.download(Json.str(file.get("url")), dest, hashes == null ? null : Json.str(hashes.get("sha1")));
        Removal.keep(dest);
        if (p.kind == Kind.MOD) checkJava(p.title, dest, instance);

        synchronized (instance) {
            Instance.Content old = instance.content.get(p.id);
            String rel = p.kind.folder + "/" + filename;
            if (old != null && !old.file.equals(rel)) {
                remove(new File(instance.dir, old.file));
                new File(instance.dir, old.file + ".disabled").delete();
            }
            Instance.Content c = new Instance.Content();
            c.projectId = p.id;
            c.slug = p.slug;
            c.title = p.title;
            c.type = p.kind.id;
            c.file = rel;
            c.versionId = Json.str(version.get("id"));
            c.versionName = Json.str(version.get("version_number"));
            c.iconUrl = p.iconUrl;
            instance.content.put(p.id, c);
            instance.save();
        }
        log.line(p.title + " " + Json.str(version.get("version_number")) + " installed into " + instance.name + ".");
    }

    /** Deletes a replaced file; Windows keeps a running game's jars locked, so those go before the next start (removeLeftovers). */
    static void remove(File f) {
        if (!f.isFile() || f.delete()) return;
        try { new File(f.getPath() + ".remove").createNewFile(); } catch (IOException ignored) {}
    }

    static void removeLeftovers(File dir) {
        File[] fs = dir.listFiles();
        if (fs != null) for (File m : fs) {
            if (!m.getName().endsWith(".remove")) continue;
            File old = new File(m.getPath().substring(0, m.getPath().length() - 7));
            if (!old.exists() || old.delete()) m.delete();
        }
    }

    /** Removes a Modrinth-installed file and its record. */
    static void uninstall(Instance instance, String projectId) {
        synchronized (instance) {
            Instance.Content c = instance.content.remove(projectId);
            if (c != null) {
                new File(instance.dir, c.file).delete();
                new File(instance.dir, c.file + ".disabled").delete();
            }
            instance.save();
        }
    }

    // ------------------------------------------------------------------ modpacks (.mrpack)

    /** Downloads a modpack and unpacks it into a brand-new instance. */
    static Instance installModpack(Project p, Instances instances, Paths paths, Installer.Log log, GameVersion v) throws IOException {
        return installModpack(p, instances, paths, log, v, null);
    }

    /** Same, with a pack version picked by the user (null = the newest that fits). */
    static Instance installModpack(Project p, Instances instances, Paths paths, Installer.Log log, GameVersion v, String versionId) throws IOException {
        log.line("Looking up modpack " + p.title + "…");
        Map<String, Object> version = versionId != null ? version(versionId) : latestVersion(p.id, Kind.MODPACK, v);
        Map<String, Object> file = primaryFile(version);
        String filename = new File(Json.str(file.get("filename"))).getName();
        File pack = new File(paths.cache, "modpacks/" + filename);
        Map<String, Object> hashes = Json.obj(file.get("hashes"));
        log.line("Downloading " + filename + "…");
        Http.download(Json.str(file.get("url")), pack, hashes == null ? null : Json.str(hashes.get("sha1")));

        ZipFile zip = new ZipFile(pack);
        try {
            ZipEntry indexEntry = zip.getEntry("modrinth.index.json");
            if (indexEntry == null) throw new IOException(filename + " is not a Modrinth modpack");
            Map<String, Object> index = Json.obj(Json.parse(readAll(zip.getInputStream(indexEntry))));
            Map<String, Object> deps = Json.obj(index.get("dependencies"));
            if (deps != null) {
                boolean fabric = deps.containsKey("fabric-loader");
                if (deps.containsKey("quilt-loader") || deps.containsKey("neoforge") || (fabric != (v.modern() || v == GameVersion.LEGACY_FABRIC)) || (deps.containsKey("forge") && v.modern())) {
                    throw new IOException(p.title + " needs a different mod loader; Sun Client runs " + v.label() + ".");
                }
                Object mc = deps.get("minecraft");
                if (mc != null && !v.id.equals(mc)) log.line("Note: this pack targets Minecraft " + mc + ".");
            }

            String name = index.get("name") != null ? Json.str(index.get("name")) : p.title;
            Instance instance = instances.create(name);
            instance.version = v.id;
            if (v.plainFabric) instance.loader = Instance.LOADER_FABRIC;
            else if (!v.modern()) instance.loader = v == GameVersion.LEGACY_FABRIC ? Instance.LOADER_LEGACY_FABRIC : Instance.LOADER_FORGE;   // the pack's, not the one you last played
            instance.iconUrl = p.iconUrl == null ? "" : p.iconUrl;
            instance.packProjectId = p.id;
            instance.packVersion = Json.str(version.get("version_number"));
            instance.save();

            List<Object> files = Json.arr(index.get("files"));
            int n = 0;
            for (Object o : files) {
                Map<String, Object> f = Json.obj(o);
                n++;
                Map<String, Object> env = Json.obj(f.get("env"));
                if (env != null && "unsupported".equals(env.get("client"))) continue;
                String path = Json.str(f.get("path"));
                File dest = safeChild(instance.dir, path);
                List<Object> urls = Json.arr(f.get("downloads"));
                if (urls.isEmpty()) continue;
                Map<String, Object> h = Json.obj(f.get("hashes"));
                log.line("  [" + n + "/" + files.size() + "] " + dest.getName());
                Http.download(Json.str(urls.get(0)), dest, h == null ? null : Json.str(h.get("sha1")));
            }

            int extracted = 0;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                String rel = null;
                if (e.getName().startsWith("overrides/")) rel = e.getName().substring(10);
                else if (e.getName().startsWith("client-overrides/")) rel = e.getName().substring(17);
                if (rel == null || rel.isEmpty() || e.isDirectory()) continue;
                File dest = safeChild(instance.dir, rel);
                dest.getParentFile().mkdirs();
                InputStream in = zip.getInputStream(e);
                OutputStream out = new FileOutputStream(dest);
                try { Http.copy(in, out); } finally { in.close(); out.close(); }
                extracted++;
            }
            log.line("Modpack " + name + " installed: " + files.size() + " files, " + extracted + " overrides.");
            return instance;
        } finally {
            zip.close();
        }
    }

    /** Resolves a pack-relative path, refusing anything that would land outside the instance folder. */
    static File safeChild(File dir, String rel) throws IOException {
        File f = new File(dir, rel).getCanonicalFile();
        String root = dir.getCanonicalPath() + File.separator;
        if (!f.getPath().startsWith(root)) throw new IOException("Modpack contains an unsafe path: " + rel);
        return f;
    }

    static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try { Http.copy(in, out); } finally { in.close(); }
        return new String(out.toByteArray(), "UTF-8");
    }

    static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8").replace("+", "%20"); } catch (UnsupportedEncodingException e) { throw new RuntimeException(e); }
    }

    /** 1234567 → "1.2M" */
    static String compact(long n) {
        if (n < 1000) return String.valueOf(n);
        if (n < 1000000) return trim(n / 1000.0) + "k";
        return trim(n / 1000000.0) + "M";
    }

    private static String trim(double d) {
        String s = d < 10 ? String.format(Locale.ROOT, "%.1f", d) : String.valueOf(Math.round(d));
        return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
    }
}
