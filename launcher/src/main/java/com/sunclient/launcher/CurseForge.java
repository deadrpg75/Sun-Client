package com.sunclient.launcher;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * CurseForge: search mods, modpacks and resource packs for 1.8.9 (Forge), install with required
 * dependencies, and install CurseForge modpacks as new instances. CurseForge's API needs a key
 * (free at console.curseforge.com), set in Settings. Some authors turn off downloads from other apps;
 * those open in the browser instead.
 */
final class CurseForge {
    private static final String API = "https://api.curseforge.com/v1";
    private static final int GAME = 432, LOADER_FORGE = 1, LOADER_FABRIC = 4;
    static final String[] SORTS = {"1", "6", "2", "11", "3"};   // featured, downloads, popularity, released, updated
    static String apiKey = "";

    private CurseForge() {}

    static boolean ready() { return apiKey != null && apiKey.trim().length() > 10; }

    private static int classId(Modrinth.Kind k) {
        switch (k) {
            case MOD: return 6;
            case MODPACK: return 4471;
            case SHADER: return 6552;
            case WORLD: return 17;
            case DATAPACK: return 6945;
            default: return 12;
        }
    }

    private static Object get(String path) throws IOException {
        if (!ready()) throw new IOException("Add your CurseForge API key in Settings to browse CurseForge");
        HttpURLConnection c = (HttpURLConnection) new URL(API + path).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(20000);
        c.setRequestProperty("x-api-key", apiKey.trim());
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "SunClientLauncher/0.6.1");
        int code = c.getResponseCode();
        if (code == 403 || code == 401) throw new IOException("CurseForge rejected the API key (check it in Settings)");
        if (code != 200) throw new IOException("CurseForge answered " + code + " for " + path);
        return Json.parse(Modrinth.readAll(c.getInputStream()));
    }

    private static String cfId(String id) { return id.startsWith("cf:") ? id.substring(3) : id; }

    private static int loaderType(GameVersion v) { return v.modern() || v == GameVersion.LEGACY_FABRIC ? LOADER_FABRIC : LOADER_FORGE; }

    static Modrinth.Page search(String query, Modrinth.Kind kind, String sortField, int offset, int limit, GameVersion v) throws IOException {
        if (v != null && kind.unavailable(true, v) != null) throw new IOException(kind.unavailable(true, v));
        String path = "/mods/search?gameId=" + GAME + "&classId=" + classId(kind) + (v == null ? "" : "&gameVersion=" + v.id)
                + (v != null && kind.forgeOnly() ? "&modLoaderType=" + loaderType(v) : "")
                + "&sortField=" + sortField + "&sortOrder=desc&index=" + offset + "&pageSize=" + Math.min(50, limit)
                + (query == null || query.trim().isEmpty() ? "" : "&searchFilter=" + Modrinth.enc(query.trim()));
        Map<String, Object> res = Json.obj(get(path));
        Modrinth.Page page = new Modrinth.Page();
        Map<String, Object> pagination = Json.obj(res.get("pagination"));
        page.total = pagination == null ? 0 : (int) Math.min(10000, Json.num(pagination.get("totalCount")));
        for (Object o : Json.arr(res.get("data"))) page.hits.add(project(Json.obj(o), kind));
        return page;
    }

    private static Modrinth.Project project(Map<String, Object> m, Modrinth.Kind kind) {
        Modrinth.Project p = new Modrinth.Project();
        p.source = "curseforge";
        p.id = "cf:" + (long) Json.num(m.get("id"));
        p.slug = Json.str(m.get("slug"));
        p.title = Json.str(m.get("name"));
        p.description = Json.str(m.get("summary"));
        List<Object> authors = Json.arr(m.get("authors"));
        p.author = authors.isEmpty() ? "" : Json.str(Json.obj(authors.get(0)).get("name"));
        Map<String, Object> logo = Json.obj(m.get("logo"));
        p.iconUrl = logo == null ? null : Json.str(logo.get("thumbnailUrl"));
        p.downloads = Json.num(m.get("downloadCount"));
        Object shots = m.get("screenshots");
        if (shots instanceof java.util.List && !((java.util.List<?>) shots).isEmpty())
            p.bannerUrl = Json.str(Json.obj(((java.util.List<?>) shots).get(0)).get("thumbnailUrl"));
        p.kind = kind;
        Map<String, Object> links = Json.obj(m.get("links"));
        p.websiteUrl = links == null ? null : Json.str(links.get("websiteUrl"));
        for (Object c : Json.arr(m.get("categories"))) p.categories.add(Json.str(Json.obj(c).get("name")));
        return p;
    }

    /** Files for the version (and its loader, for mods), as CurseForge lists them. */
    private static List<Object> listFiles(String id, Modrinth.Kind kind, GameVersion v) throws IOException {
        String path = "/mods/" + cfId(id) + "/files?gameVersion=" + v.id + "&pageSize=50"
                + (kind.forgeOnly() ? "&modLoaderType=" + loaderType(v) : "");
        return Json.arr(Json.obj(get(path)).get("data"));
    }

    /** The files that fit, newest first, for the version picker. Version ids are "cf:<file id>". */
    static List<Modrinth.Version> versions(String id, Modrinth.Kind kind, GameVersion v) throws IOException {
        List<Map<String, Object>> files = new ArrayList<Map<String, Object>>();
        for (Object o : listFiles(id, kind, v)) files.add(Json.obj(o));
        Collections.sort(files, (a, b) -> Double.compare(Json.num(b.get("id")), Json.num(a.get("id"))));
        List<Modrinth.Version> out = new ArrayList<Modrinth.Version>();
        for (Map<String, Object> f : files) {
            Modrinth.Version ver = new Modrinth.Version();
            ver.id = "cf:" + (long) Json.num(f.get("id"));
            ver.name = Json.str(f.get("displayName"));
            int rt = (int) Json.num(f.get("releaseType"));
            ver.type = rt == 2 ? "beta" : rt == 3 ? "alpha" : "release";
            String d = Json.str(f.get("fileDate"));
            ver.date = d != null && d.length() >= 10 ? d.substring(0, 10) : "";
            out.add(ver);
        }
        return out;
    }

    /** One file by id (a choice from the picker). */
    private static Map<String, Object> file(String id, String fileId) throws IOException {
        return Json.obj(Json.obj(get("/mods/" + cfId(id) + "/files/" + cfId(fileId))).get("data"));
    }

    /** The newest file for the version if it's newer than {@code have} ("cf:<file id>"), else null. */
    static Map<String, Object> newer(String id, String have, GameVersion v) throws IOException {
        Map<String, Object> f = latestFile(id, Modrinth.Kind.MOD, v);
        long old = have == null || !have.startsWith("cf:") ? 0 : Long.parseLong(have.substring(3));
        return old == 0 || Json.num(f.get("id")) <= old ? null : f;
    }

    /** A mod by id ("cf:<id>"). */
    static Modrinth.Project project(String id) throws IOException {
        return project(Json.obj(Json.obj(get("/mods/" + cfId(id))).get("data")), Modrinth.Kind.MOD);
    }

    /** Newest file for the version (and its loader, for mods), preferring releases. */
    private static Map<String, Object> latestFile(String id, Modrinth.Kind kind, GameVersion v) throws IOException {
        List<Object> files = listFiles(id, kind, v);
        if (files.isEmpty()) throw new IOException("No " + v.id + " file on CurseForge");
        Map<String, Object> best = null;
        for (Object o : files) {
            Map<String, Object> f = Json.obj(o);
            if (best == null || (Json.num(f.get("releaseType")) == 1 && Json.num(best.get("releaseType")) != 1)
                    || (Json.num(f.get("releaseType")) == Json.num(best.get("releaseType")) && Json.num(f.get("id")) > Json.num(best.get("id")))) best = f;
        }
        return best;
    }

    static String sha1(Map<String, Object> file) {
        for (Object o : Json.arr(file.get("hashes"))) {
            Map<String, Object> h = Json.obj(o);
            if (Json.num(h.get("algo")) == 1) return Json.str(h.get("value"));
        }
        return null;
    }

    static String downloadUrl(Map<String, Object> file, String projectTitle) throws IOException {
        String url = Json.str(file.get("downloadUrl"));
        if (url == null || url.isEmpty())
            throw new IOException(projectTitle + "'s author only allows downloads on the CurseForge website");
        return url.replace(" ", "%20");
    }

    static void install(Modrinth.Project p, Instance instance, Installer.Log log) throws IOException { install(p, instance, log, (String) null); }

    /** Same, with a file picked by the user ("cf:<file id>", null = the newest that fits). */
    static void install(Modrinth.Project p, Instance instance, Installer.Log log, String fileId) throws IOException {
        if (p.kind == Modrinth.Kind.MODPACK) throw new IOException("Modpacks are installed as a new instance");
        install(p, instance, log, new HashSet<String>(), fileId);
        instance.pin(p.id, fileId != null);
    }

    private static void install(Modrinth.Project p, Instance instance, Installer.Log log, Set<String> seen, String fileId) throws IOException {
        if (!seen.add(p.id)) return;
        log.line("Looking up " + p.title + " on CurseForge…");
        Map<String, Object> file = fileId != null ? file(p.id, fileId) : latestFile(p.id, p.kind, instance.browse());
        // what it needs comes first: a download cut short never leaves a mod that stops the game from starting
        if (p.kind == Modrinth.Kind.MOD) for (Object o : Json.arr(file.get("dependencies"))) {
            Map<String, Object> d = Json.obj(o);
            if (Json.num(d.get("relationType")) != 3) continue;          // 3 = required
            String depId = "cf:" + (long) Json.num(d.get("modId"));
            if (instance.has(depId) || seen.contains(depId)) continue;
            try {
                Modrinth.Project dep = project(Json.obj(Json.obj(get("/mods/" + cfId(depId))).get("data")), Modrinth.Kind.MOD);
                log.line(p.title + " needs " + dep.title + ".");
                install(dep, instance, log, seen, null);
            } catch (IOException e) {
                log.line("Could not install dependency " + depId + ": " + e.getMessage());
            }
        }
        String filename = new File(Json.str(file.get("fileName"))).getName();
        File dest = new File(new File(instance.dir, p.kind.folder), filename);
        log.line("Downloading " + filename + " into " + instance.name + "…");
        Http.download(downloadUrl(file, p.title), dest, sha1(file));
        Removal.keep(dest);
        if (p.kind == Modrinth.Kind.MOD) Modrinth.checkJava(p.title, dest, instance);
        if (p.kind == Modrinth.Kind.WORLD) {                  // a map: unpack the .zip into saves/<map>/
            File world = Worlds.unpack(dest, new File(instance.dir, "saves"), p.title);
            dest.delete();
            filename = world.getName();
            log.line("Unpacked the map into saves/" + filename + ".");
        }
        synchronized (instance) {
            Instance.Content old = instance.content.get(p.id);
            String rel = p.kind.folder + "/" + filename;
            if (old != null && !old.file.equals(rel)) Modrinth.remove(new File(instance.dir, old.file));
            Instance.Content c = new Instance.Content();
            c.projectId = p.id;
            c.slug = p.slug;
            c.title = p.title;
            c.type = p.kind.id;
            c.file = rel;
            c.versionId = "cf:" + (long) Json.num(file.get("id"));
            c.versionName = Json.str(file.get("displayName"));
            c.iconUrl = p.iconUrl;
            instance.content.put(p.id, c);
            instance.save();
        }
        log.line(p.title + " installed into " + instance.name + " (from CurseForge).");
    }

    /** Downloads a CurseForge modpack (.zip with manifest.json) into a new instance. */
    static Instance installModpack(Modrinth.Project p, Instances instances, Paths paths, Installer.Log log, GameVersion v) throws IOException {
        return installModpack(p, instances, paths, log, v, null);
    }

    /** Same, with a pack file picked by the user (null = the newest that fits). */
    static Instance installModpack(Modrinth.Project p, Instances instances, Paths paths, Installer.Log log, GameVersion v, String fileId) throws IOException {
        log.line("Looking up modpack " + p.title + " on CurseForge…");
        Map<String, Object> file = fileId != null ? file(p.id, fileId) : latestFile(p.id, Modrinth.Kind.MODPACK, v);
        String filename = new File(Json.str(file.get("fileName"))).getName();
        File pack = new File(paths.cache, "modpacks/" + filename);
        Http.download(downloadUrl(file, p.title), pack, sha1(file));
        return installPackFile(pack, p, instances, log);
    }

    /** Installs a CurseForge modpack .zip from disk (also used for "Import modpack"). */
    static Instance installPackFile(File pack, Modrinth.Project p, Instances instances, Installer.Log log) throws IOException {
        ZipFile zip = new ZipFile(pack);
        try {
            ZipEntry me = zip.getEntry("manifest.json");
            if (me == null) throw new IOException(pack.getName() + " is not a CurseForge modpack");
            Map<String, Object> manifest = Json.obj(Json.parse(Modrinth.readAll(zip.getInputStream(me))));
            Map<String, Object> mc = Json.obj(manifest.get("minecraft"));
            GameVersion target = GameVersion.of(mc == null ? null : Json.str(mc.get("version")));
            if (mc != null && !target.id.equals(mc.get("version"))) log.line("Note: this pack targets Minecraft " + mc.get("version") + ".");
            String name = manifest.get("name") != null ? Json.str(manifest.get("name")) : (p != null ? p.title : pack.getName());
            Instance instance = instances.create(name);
            instance.version = target.id;
            boolean fab = false;
            for (Object lo : Json.arr(mc == null ? null : mc.get("modLoaders"))) {
                String lid = Json.str(Json.obj(lo).get("id"));
                if (lid != null && lid.startsWith("fabric")) fab = true;
            }
            if (!target.modern()) instance.loader = fab ? Instance.LOADER_LEGACY_FABRIC : Instance.LOADER_FORGE;
            if (fab && target.plain()) { instance.loader = Instance.LOADER_FABRIC; instance.setupPending = true; }
            if (p != null) { instance.iconUrl = p.iconUrl == null ? "" : p.iconUrl; instance.packProjectId = p.id; }
            instance.packVersion = manifest.get("version") == null ? "" : Json.str(manifest.get("version"));
            instance.save();

            List<Object> files = Json.arr(manifest.get("files"));
            int n = 0, skipped = 0;
            for (Object o : files) {
                Map<String, Object> f = Json.obj(o);
                n++;
                long pid = (long) Json.num(f.get("projectID")), fid = (long) Json.num(f.get("fileID"));
                try {
                    Map<String, Object> info = Json.obj(Json.obj(get("/mods/" + pid + "/files/" + fid)).get("data"));
                    String fn = new File(Json.str(info.get("fileName"))).getName();
                    log.line("  [" + n + "/" + files.size() + "] " + fn);
                    Http.download(downloadUrl(info, fn), new File(instance.mods(), fn), sha1(info));
                } catch (IOException e) {
                    skipped++;
                    log.line("  Skipped project " + pid + ": " + e.getMessage());
                }
            }
            String overrides = manifest.get("overrides") == null ? "overrides" : Json.str(manifest.get("overrides"));
            int extracted = 0;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (!e.getName().startsWith(overrides + "/") || e.isDirectory()) continue;
                String rel = e.getName().substring(overrides.length() + 1);
                if (rel.isEmpty()) continue;
                File dest = Modrinth.safeChild(instance.dir, rel);
                dest.getParentFile().mkdirs();
                InputStream in = zip.getInputStream(e);
                OutputStream out = new FileOutputStream(dest);
                try { Http.copy(in, out); } finally { in.close(); out.close(); }
                extracted++;
            }
            log.line("Modpack " + name + " installed: " + (files.size() - skipped) + " mods, " + extracted + " overrides"
                    + (skipped > 0 ? ", " + skipped + " need a manual download from CurseForge" : "") + ".");
            return instance;
        } finally {
            zip.close();
        }
    }
}
