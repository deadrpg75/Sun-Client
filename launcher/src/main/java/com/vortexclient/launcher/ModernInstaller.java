package com.vortexclient.launcher;

import java.io.*;
import java.util.*;

/**
 * Installs a modern Minecraft version (1.13+ version JSON with rule based libraries and arguments) together with
 * Fabric Loader, and works out the full launch command parts: classpath, main class, JVM and game arguments.
 */
final class ModernInstaller {
    private static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final String FABRIC_META = "https://meta.fabricmc.net/v2/versions/loader/";

    static final class Result {
        final List<File> classpath = new ArrayList<File>();
        String mainClass, assetIndex, versionName, loaderVersion;
        File natives;
        /** Argument templates (with ${...} placeholders) from the version JSON and the Fabric profile, rules applied. */
        final List<String> jvmArgs = new ArrayList<String>(), gameArgs = new ArrayList<String>();
        String loggingArgument;
    }

    private final Paths paths;
    private final Installer.Log log;
    private final GameVersion version;

    ModernInstaller(Paths paths, GameVersion version, Installer.Log log) {
        this.paths = paths;
        this.version = version;
        this.log = log;
    }

    Result install(boolean arm64) throws Exception {
        paths.create();
        Result r = new Result();
        String mc = version.id;
        log.line("Fetching version info for " + mc + "…");
        Map<String, Object> vanilla = versionJson(mc);
        String loader = loaderVersion(mc);
        Map<String, Object> fabric = fabricProfile(mc, loader);
        r.loaderVersion = loader;
        r.versionName = Json.str(fabric.get("id"));
        r.mainClass = Json.str(fabric.get("mainClass"));
        r.natives = new File(paths.base, "natives-" + mc);
        r.natives.mkdirs();

        // Fabric's libraries first: they win over the same artifact in Mojang's list (ASM, for example)
        Set<String> seen = new HashSet<String>();
        log.line("Downloading Fabric Loader " + loader + "…");
        for (Object o : Json.arr(fabric.get("libraries"))) {
            Map<String, Object> lib = Json.obj(o);
            String name = Json.str(lib.get("name"));
            String repo = lib.get("url") != null ? Json.str(lib.get("url")) : "https://maven.fabricmc.net/";
            if (!repo.endsWith("/")) repo += "/";
            if (!seen.add(key(name))) continue;
            File f = new File(paths.libraries, Installer.mavenPath(name));
            Http.download(repo + Installer.mavenPath(name), f, lib.get("sha1") != null ? Json.str(lib.get("sha1")) : null);
            r.classpath.add(f);
        }

        log.line("Downloading Minecraft " + mc + " libraries…");
        for (Object o : Json.arr(vanilla.get("libraries"))) {
            Map<String, Object> lib = Json.obj(o);
            if (!rulesAllow(Json.arr(lib.get("rules")), arm64)) continue;
            String name = Json.str(lib.get("name"));
            // macOS natives come as natives-macos (Intel) and natives-macos-arm64: only take this machine's
            if (name.endsWith(":natives-macos") && arm64) continue;
            if (name.endsWith(":natives-macos-arm64") && !arm64) continue;
            Map<String, Object> downloads = Json.obj(lib.get("downloads"));
            Map<String, Object> artifact = downloads == null ? null : Json.obj(downloads.get("artifact"));
            if (artifact == null || !seen.add(key(name))) continue;
            File f = new File(paths.libraries, Json.str(artifact.get("path")));
            Http.download(Json.str(artifact.get("url")), f, Json.str(artifact.get("sha1")));
            r.classpath.add(f);
        }

        Map<String, Object> client = Json.obj(Json.obj(vanilla.get("downloads")).get("client"));
        File clientJar = new File(paths.versions, mc + "/" + mc + ".jar");
        log.line("Downloading Minecraft " + mc + "…");
        Http.download(Json.str(client.get("url")), clientJar, Json.str(client.get("sha1")));
        r.classpath.add(clientJar);

        Installer shared = new Installer(paths, log);
        r.assetIndex = shared.downloadAssets(vanilla);
        r.loggingArgument = shared.downloadLoggingConfig(vanilla);

        Map<String, Object> vArgs = Json.obj(vanilla.get("arguments")), fArgs = Json.obj(fabric.get("arguments"));
        addArgs(r.jvmArgs, Json.arr(vArgs.get("jvm")), arm64);
        if (fArgs != null) addArgs(r.jvmArgs, Json.arr(fArgs.get("jvm")), arm64);
        addArgs(r.gameArgs, Json.arr(vArgs.get("game")), arm64);
        if (fArgs != null) addArgs(r.gameArgs, Json.arr(fArgs.get("game")), arm64);
        log.line("Install complete (Minecraft " + mc + ", Fabric Loader " + loader + ").");
        return r;
    }

    /** group:artifact[:classifier], without the version. */
    private static String key(String coord) {
        String[] p = coord.split(":");
        return p[0] + ":" + p[1] + (p.length > 3 ? ":" + p[3] : "");
    }

    private Map<String, Object> versionJson(String mc) throws IOException {
        File f = new File(paths.versions, mc + "/" + mc + ".json");
        try {
            Map<String, Object> manifest = Json.obj(Json.parse(Http.getString(MANIFEST)));
            for (Object o : Json.arr(manifest.get("versions"))) {
                Map<String, Object> v = Json.obj(o);
                if (mc.equals(v.get("id"))) {
                    Http.download(Json.str(v.get("url")), f, Json.str(v.get("sha1")));
                    return Json.obj(Json.parse(Installer.readFile(f)));
                }
            }
            throw new IOException("Version " + mc + " not found in Mojang's manifest");
        } catch (IOException e) {
            if (!f.isFile()) throw e;
            log.line("Couldn't reach Mojang (" + e.getMessage() + "), using the downloaded files.");
            return Json.obj(Json.parse(Installer.readFile(f)));
        }
    }

    /** The newest stable Fabric Loader for this version (remembered for offline starts). */
    private String loaderVersion(String mc) {
        File cache = new File(paths.versions, mc + "/fabric-loader.txt");
        try {
            List<Object> list = Json.arr(Json.parse(Http.getString(FABRIC_META + mc)));
            for (Object o : list) {
                Map<String, Object> l = Json.obj(Json.obj(o).get("loader"));
                if (l != null && Boolean.TRUE.equals(l.get("stable"))) {
                    String v = Json.str(l.get("version"));
                    write(cache, v);
                    return v;
                }
            }
        } catch (Exception e) {
            log.line("Couldn't reach Fabric (" + e.getMessage() + ").");
        }
        try { if (cache.isFile()) return Installer.readFile(cache).trim(); } catch (IOException ignored) {}
        return version.loaderVersion;
    }

    private Map<String, Object> fabricProfile(String mc, String loader) throws IOException {
        File f = new File(paths.versions, "fabric-loader-" + loader + "-" + mc + "/fabric-loader-" + loader + "-" + mc + ".json");
        try {
            String json = Http.getString(FABRIC_META + mc + "/" + loader + "/profile/json");
            Json.obj(Json.parse(json));            // valid before it replaces the cached copy
            write(f, json);
        } catch (IOException e) {
            if (!f.isFile()) throw e;
        }
        return Json.obj(Json.parse(Installer.readFile(f)));
    }

    private static void write(File f, String s) throws IOException {
        f.getParentFile().mkdirs();
        Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8");
        try { w.write(s); } finally { w.close(); }
    }

    /** Arguments are strings or {rules, value} objects whose value is a string or a list. */
    private static void addArgs(List<String> out, List<Object> args, boolean arm64) {
        if (args == null) return;
        for (Object o : args) {
            if (o instanceof String) { out.add((String) o); continue; }
            Map<String, Object> a = Json.obj(o);
            if (a == null || !rulesAllow(Json.arr(a.get("rules")), arm64)) continue;
            Object v = a.get("value");
            if (v instanceof String) out.add((String) v);
            else for (Object x : Json.arr(v)) out.add(Json.str(x));
        }
    }

    /**
     * Mojang rules: allowed if the last matching rule says "allow". Evaluated for this Mac. Feature rules (demo,
     * custom resolution, quick play) only match when Sun Client sets that feature, which it never does.
     */
    static boolean rulesAllow(List<Object> rules, boolean arm64) {
        if (rules == null || rules.isEmpty()) return true;
        boolean allowed = false;
        String osName = Platform.isMac() ? "osx" : System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win") ? "windows" : "linux";
        for (Object o : rules) {
            Map<String, Object> rule = Json.obj(o);
            boolean matches = true;
            Map<String, Object> os = Json.obj(rule.get("os"));
            if (os != null) {
                if (os.get("name") != null && !osName.equals(os.get("name"))) matches = false;
                if (os.get("arch") != null) {
                    String want = Json.str(os.get("arch"));
                    boolean is = want.equals("x86") ? false : want.equals("arm64") || want.equals("aarch64") ? arm64 : !arm64;
                    if (!is) matches = false;
                }
            }
            if (rule.get("features") != null) matches = false;
            if (matches) allowed = "allow".equals(rule.get("action"));
        }
        return allowed;
    }
}
