package com.sunclient.launcher;

import java.io.*;
import java.util.*;

/**
 * The Solar mod for an instance, downloaded per version from the GitHub releases of deadrpg75/Sun-Client instead of
 * being carried inside the launcher.
 *
 * Release assets: {@code SunClient-solar-<minecraft version>-<loader>.jar}, loader = forge | legacyfabric | fabric
 * (SunClient-solar-1.8.9-forge.jar, SunClient-solar-1.8.9-legacyfabric.jar, SunClient-solar-1.21.11-fabric.jar,
 * SunClient-solar-26.4-fabric.jar). The release tagged for this launcher (v&lt;VERSION&gt;) wins, otherwise the newest
 * release that has the asset. Every download must match the SHA-256 GitHub lists for the asset ("digest"), or a
 * "&lt;asset&gt;.sha256" file next to it; otherwise it is refused. Verified jars are kept in cache/solar/&lt;tag&gt;/.
 *
 * Files the launcher doesn't carry (1.21.9 / 1.21.10) come from the repository's branch "solar-files" instead:
 * solar-files.properties lists their SHA-256, and only exactly that file is accepted.
 *
 * Until releases carry these assets, the jar bundled in the launcher is the fallback (sun.solar.bundled=false turns
 * that off). Test hooks: -Dsun.solar.api=file:releases.json.
 */
final class SolarJars {
    /** No release carries the file. */
    static final class NotOut extends IOException { NotOut(String m) { super(m); } }

    private SolarJars() {}

    private static List<Object> releases;
    private static long releasesAt;

    static String assetName(Instance in) {
        GameVersion v = in.game();
        String loader = v == GameVersion.LEGACY ? (in.legacyFabric() ? "legacyfabric" : "forge") : "fabric";
        // one jar covers a whole family (sun-client-1.21.10.jar = 1.21.9 and 1.21.10): named after its newest version
        String id = v.familyBuild ? v.modResource.replace("sun-client-", "").replace(".jar", "") : v.id;
        return "SunClient-solar-" + id + "-" + loader + ".jar";
    }

    /** The bundled copy for this instance inside the launcher jar (resource name), or null. */
    static String bundledResource(Instance in) {
        GameVersion v = in.game();
        if (!v.solar()) return null;
        return "/" + (in.legacyFabric() ? "sun-client-legacyfabric.jar" : v.modResource);
    }

    /**
     * The Solar jar for this instance: the one bundled in this launcher, else downloaded (or cached). Null for versions with no
     * Solar build. Throws with a clear message when neither works.
     */
    static File get(Paths paths, Instance in, Installer.Log log) throws IOException {
        if (!in.game().solar()) return null;
        String asset = assetName(in);
        // The copy built into this launcher first: it is the same build as the launcher (the updater keeps the
        // launcher on the newest release), and a local build carries fixes the last release doesn't have yet.
        String own = bundledResource(in);
        if (own != null && !"false".equals(System.getProperty("sun.solar.bundled"))) {
            InputStream bundled = SolarJars.class.getResourceAsStream(own);
            if (bundled != null) {
                File f = new File(paths.cache, "solar/bundled/" + asset);
                f.getParentFile().mkdirs();
                OutputStream out = new FileOutputStream(f);
                try { Http.copy(bundled, out); } finally { bundled.close(); out.close(); }
                return f;
            }
        }
        IOException failure;
        try {
            return download(paths, asset, log);
        } catch (IOException e) {
            failure = e;
        }
        File cached = newestCached(paths, asset);
        if (cached != null) {
            log.line("Couldn't check for a newer Solar mod (" + failure.getMessage() + "), using the one downloaded before.");
            return cached;
        }
        String res = bundledResource(in);
        if (res != null && !"false".equals(System.getProperty("sun.solar.bundled"))) {
            InputStream bundled = SolarJars.class.getResourceAsStream(res);
            if (bundled != null) {
                File f = new File(paths.cache, "solar/bundled/" + asset);
                f.getParentFile().mkdirs();
                OutputStream out = new FileOutputStream(f);
                try { Http.copy(bundled, out); } finally { bundled.close(); out.close(); }
                log.line("Solar mod: " + failure.getMessage() + " Using the copy built into this launcher.");
                return f;
            }
        }
        if (failure instanceof NotOut) throw failure;
        throw new IOException("Couldn't get the Solar mod for Minecraft " + in.game().id + ": " + failure.getMessage());
    }

    private static File download(Paths paths, String asset, Installer.Log log) throws IOException {
        String[] found = find(asset);                     // {tag, url, sha256}
        if (found == null) throw new NotOut("No Sun Client release has " + asset + " yet.");
        File dest = new File(paths.cache, "solar/" + found[0] + "/" + asset);
        if (dest.isFile() && found[2].equals(Updater.sha256(dest))) return dest;
        log.line("Downloading the Solar mod (" + asset + ", " + found[0] + ")…");
        dest.getParentFile().mkdirs();
        File tmp = new File(dest.getPath() + ".part");
        InputStream in = Updater.openStream(found[1]);
        OutputStream out = new FileOutputStream(tmp);
        try { Http.copy(in, out); } finally { in.close(); out.close(); }
        String got = Updater.sha256(tmp);
        if (!found[2].equals(got)) {
            tmp.delete();
            throw new IOException("The download of " + asset + " is damaged (SHA-256 " + got + ", GitHub lists " + found[2] + "). Try again.");
        }
        if (dest.exists() && !dest.delete()) throw new IOException("Cannot replace " + dest);
        if (!tmp.renameTo(dest)) throw new IOException("Cannot move " + tmp + " to " + dest);
        log.line("Solar mod verified (SHA-256 " + got.substring(0, 12) + "…).");
        return dest;
    }

    /** {tag, download url, sha256} of the best release with this asset, or null. */
    private static String[] find(String asset) throws IOException {
        String sha0 = listed(asset);
        if (sha0 != null) return new String[]{sha0.substring(0, 12), System.getProperty("sun.solar.files",
                "https://raw.githubusercontent.com/" + Updater.REPO + "/solar-files/") + sha0 + ".jar", sha0};
        String[] best = null;
        for (Object o : list()) {
            Map<String, Object> r = Json.obj(o);
            if (r == null || Boolean.TRUE.equals(r.get("draft"))) continue;
            String tag = Json.str(r.get("tag_name"));
            List<Object> assets = Json.arr(r.get("assets"));
            if (assets == null) continue;
            Map<String, Object> file = null, sumFile = null;
            for (Object a : assets) {
                Map<String, Object> m = Json.obj(a);
                String n = Json.str(m.get("name"));
                if (asset.equals(n)) file = m;
                else if ((asset + ".sha256").equals(n)) sumFile = m;
            }
            if (file == null) continue;
            String sha = null;
            Object digest = file.get("digest");
            if (digest != null && Json.str(digest).startsWith("sha256:")) sha = Json.str(digest).substring(7);
            if (sha == null && sumFile != null) sha = Updater.read(Json.str(sumFile.get("browser_download_url"))).trim().split("\\s+")[0];
            if (sha == null || !sha.matches("[0-9a-fA-F]{64}")) continue;        // no checksum: never trusted
            String[] cand = {tag, Json.str(file.get("browser_download_url")), sha.toLowerCase(Locale.ROOT)};
            if (tag.startsWith("v" + LauncherWindow.VERSION)) return cand;       // made for this launcher
            if (best == null) best = cand;                                       // GitHub lists newest first
        }
        return best;
    }

    /** SHA-256 of a file on the repository's "solar-files" branch, as listed in this launcher (tools/solar-files), or null. */
    private static String listed(String asset) throws IOException {
        InputStream in = SolarJars.class.getResourceAsStream("/solar-files.properties");
        if (in == null) return null;
        Properties p = new Properties();
        try { p.load(in); } finally { in.close(); }
        String sha = p.getProperty(asset, "").trim();
        return sha.matches("[0-9a-f]{64}") ? sha : null;
    }

    private static synchronized List<Object> list() throws IOException {
        if (releases != null && System.currentTimeMillis() - releasesAt < 600_000) return releases;
        String api = System.getProperty("sun.solar.api", "https://api.github.com/repos/" + Updater.REPO + "/releases?per_page=30");
        releases = Json.arr(Json.parse(Updater.read(api)));
        releasesAt = System.currentTimeMillis();
        return releases;
    }

    /** A jar verified earlier (any release), newest first by file time. */
    private static File newestCached(Paths paths, String asset) {
        File[] tags = new File(paths.cache, "solar").listFiles();
        File best = null;
        if (tags != null) for (File t : tags) {
            if (t.getName().equals("bundled")) continue;
            File f = new File(t, asset);
            if (f.isFile() && (best == null || f.lastModified() > best.lastModified())) best = f;
        }
        return best;
    }
}
