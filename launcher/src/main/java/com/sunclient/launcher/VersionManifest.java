package com.sunclient.launcher;

import java.io.*;
import java.util.*;

/**
 * Mojang's version manifest (the list the vanilla launcher shows). Cached in cache/version_manifest_v2.json so the
 * list still opens offline.
 */
final class VersionManifest {
    static final String URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    static final class Entry {
        final String id, type, url, sha1, released;
        Entry(String id, String type, String url, String sha1, String released) {
            this.id = id; this.type = type; this.url = url; this.sha1 = sha1; this.released = released;
        }
        boolean release() { return "release".equals(type); }
    }

    private static List<Entry> cached;
    private static long cachedAt;

    private VersionManifest() {}

    /** Every version, newest first (Mojang's order). Refreshed at most every 10 minutes. */
    static synchronized List<Entry> all(Paths paths) throws IOException {
        if (cached != null && System.currentTimeMillis() - cachedAt < 600_000) return cached;
        File cache = new File(paths.cache, "version_manifest_v2.json");
        String json;
        try {
            json = Http.getString(System.getProperty("sun.manifest", URL));
            Json.obj(Json.parse(json));
            cache.getParentFile().mkdirs();
            Writer w = new OutputStreamWriter(new FileOutputStream(cache), "UTF-8");
            try { w.write(json); } finally { w.close(); }
        } catch (IOException e) {
            if (!cache.isFile()) throw new IOException("Couldn't load Minecraft's version list (" + e.getMessage() + ")", e);
            json = Installer.readFile(cache);
        }
        List<Entry> out = new ArrayList<Entry>();
        for (Object o : Json.arr(Json.obj(Json.parse(json)).get("versions"))) {
            Map<String, Object> v = Json.obj(o);
            out.add(new Entry(Json.str(v.get("id")), Json.str(v.get("type")), Json.str(v.get("url")),
                    v.get("sha1") == null ? null : Json.str(v.get("sha1")), Json.str(v.get("releaseTime"))));
        }
        cached = out;
        cachedAt = System.currentTimeMillis();
        return out;
    }

    /** Only full releases (what the picker lists). */
    static List<Entry> releases(Paths paths) throws IOException {
        List<Entry> out = new ArrayList<Entry>();
        for (Entry e : all(paths)) if (e.release()) out.add(e);
        return out;
    }

    static Entry find(Paths paths, String id) throws IOException {
        for (Entry e : all(paths)) if (e.id.equals(id)) return e;
        return null;
    }
}
