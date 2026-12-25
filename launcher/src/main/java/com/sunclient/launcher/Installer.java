package com.sunclient.launcher;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Downloads Minecraft 1.8.9, Forge 1.8.9 and their libraries/assets, and prepares the natives folder. */
final class Installer {
    static final String MC_VERSION = "1.8.9";
    static final String FORGE_VERSION = "1.8.9-11.15.1.2318-1.8.9";
    private static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final String RESOURCES = "https://resources.download.minecraft.net/";
    private static final String[] REPOS = {
            "https://libraries.minecraft.net/",
            "https://maven.minecraftforge.net/",
            "https://repo1.maven.org/maven2/",
    };

    /** Forge 1.8.9's extra libraries (from its installer profile). Vanilla libraries come from Mojang's JSON. */
    private static final String[] FORGE_LIBRARIES = {
            "net.minecraft:launchwrapper:1.12",
            "org.ow2.asm:asm-all:5.0.3",
            "jline:jline:2.13",
            "com.typesafe.akka:akka-actor_2.11:2.3.3",
            "com.typesafe:config:1.2.1",
            "org.scala-lang:scala-actors-migration_2.11:1.1.0",
            "org.scala-lang:scala-compiler:2.11.1",
            "org.scala-lang.plugins:scala-continuations-library_2.11:1.0.2",
            "org.scala-lang.plugins:scala-continuations-plugin_2.11.1:1.0.2",
            "org.scala-lang:scala-library:2.11.1",
            "org.scala-lang:scala-parser-combinators_2.11:1.0.1",
            "org.scala-lang:scala-reflect:2.11.1",
            "org.scala-lang:scala-swing_2.11:1.0.1",
            "org.scala-lang:scala-xml_2.11:1.0.2",
            "lzma:lzma:0.0.1",
            "net.sf.jopt-simple:jopt-simple:4.6",
            "java3d:vecmath:1.5.2",
            "net.sf.trove4j:trove4j:3.0.3",
    };

    static final class Result {
        final List<File> classpath = new ArrayList<File>();
        String assetIndex;
        /** Main class: Forge's launchwrapper, or Legacy Fabric's Knot. */
        String mainClass = "net.minecraft.launchwrapper.Launch";
        boolean legacyFabric;
        String loggingArgument; // log4j config that patches the Log4Shell exploit on old versions
    }

    interface Log { void line(String s); }

    private final Paths paths;
    private final Log log;

    Installer(Paths paths, Log log) {
        this.paths = paths;
        this.log = log;
    }

    Result install(Platform.JavaInfo java) throws Exception { return install(java, false); }

    /** {@code legacyFabric}: Legacy Fabric's loader and libraries instead of Forge's. */
    Result install(Platform.JavaInfo java, boolean legacyFabric) throws Exception {
        paths.create();
        Result result = new Result();

        log.line("Fetching version info for " + MC_VERSION + "…");
        Map<String, Object> version = versionJson();

        // Loader first, then its libraries, then vanilla libraries, then the game jar.
        Set<String> seen = new HashSet<String>();
        if (legacyFabric) {
            installLegacyFabric(result, seen);
        } else {
            installForge(result, seen);
        }
        installVanilla(version, result, seen, java);
        return result;
    }

    private void installForge(Result result, Set<String> seen) throws IOException {
        File forge = mavenFile("net.minecraftforge:forge:" + FORGE_VERSION + ":universal");
        log.line("Downloading Forge " + FORGE_VERSION + "…");
        Http.download("https://maven.minecraftforge.net/" + mavenPath("net.minecraftforge:forge:" + FORGE_VERSION + ":universal"), forge, null);
        result.classpath.add(forge);

        log.line("Downloading Forge libraries…");
        int at = 0;
        Progress.stage("Downloading Forge", 0.15f, 0.2f);
        for (String coord : FORGE_LIBRARIES) {
            Progress.at(at++, FORGE_LIBRARIES.length);
            seen.add(groupArtifact(coord));
            File f = mavenFile(coord);
            List<String> urls = new ArrayList<String>();
            for (String repo : REPOS) urls.add(repo + mavenPath(coord));
            Http.downloadFirst(urls, f);
            result.classpath.add(f);
        }
    }

    static final String LEGACY_FABRIC_META = "https://meta.legacyfabric.net/v2/versions/loader/" + MC_VERSION;

    /**
     * Legacy Fabric: the launch profile from meta.legacyfabric.net for the newest stable loader (cached, so it
     * also starts offline). Its LWJGL entries are skipped: 1.8.9's own LWJGL 2 (or our arm64 build) stays.
     */
    private void installLegacyFabric(Result result, Set<String> seen) throws IOException {
        File cached = new File(paths.versions, MC_VERSION + "-legacyfabric/profile.json");
        Map<String, Object> profile;
        try {
            String loader = null;
            for (Object o : Json.arr(Json.parse(Http.getString(LEGACY_FABRIC_META)))) {
                Map<String, Object> l = Json.obj(Json.obj(o).get("loader"));
                if (l != null && !Boolean.FALSE.equals(l.get("stable"))) { loader = Json.str(l.get("version")); break; }
            }
            if (loader == null) throw new IOException("no Legacy Fabric loader for " + MC_VERSION);
            log.line("Legacy Fabric Loader " + loader + "…");
            String json = Http.getString(LEGACY_FABRIC_META + "/" + loader + "/profile/json");
            profile = Json.obj(Json.parse(json));
            cached.getParentFile().mkdirs();
            Writer w = new OutputStreamWriter(new FileOutputStream(cached), "UTF-8");
            try { w.write(json); } finally { w.close(); }
        } catch (IOException e) {
            if (!cached.isFile()) throw e;
            log.line("Couldn't reach Legacy Fabric (" + e.getMessage() + "), using the downloaded loader.");
            profile = Json.obj(Json.parse(readFile(cached)));
        }
        result.mainClass = Json.str(profile.get("mainClass"));
        result.legacyFabric = true;
        log.line("Downloading Legacy Fabric libraries…");
        int at = 0;
        Progress.stage("Downloading Legacy Fabric", 0.15f, 0.2f);
        for (Object o : Json.arr(profile.get("libraries"))) {
            Progress.at(at++, Json.arr(profile.get("libraries")).size());
            Map<String, Object> lib = Json.obj(o);
            String coord = Json.str(lib.get("name"));
            if (coord.startsWith("org.lwjgl")) continue;
            seen.add(groupArtifact(coord));
            File f = mavenFile(coord);
            String repo = lib.get("url") != null ? Json.str(lib.get("url")) : "https://repo.legacyfabric.net/repository/legacyfabric/";
            if (!repo.endsWith("/")) repo += "/";
            List<String> urls = new ArrayList<String>();
            urls.add(repo + mavenPath(coord));
            for (String r : REPOS) urls.add(r + mavenPath(coord));
            Http.downloadFirst(urls, f);
            result.classpath.add(f);
        }
    }

    private void installVanilla(Map<String, Object> version, Result result, Set<String> seen, Platform.JavaInfo java) throws Exception {
        log.line("Downloading Minecraft libraries…");
        List<File> nativeJars = new ArrayList<File>();
        int lib0 = 0, libs = Json.arr(version.get("libraries")).size();
        Progress.stage("Downloading libraries", 0.2f, 0.32f);
        for (Object o : Json.arr(version.get("libraries"))) {
            Progress.at(lib0++, libs);
            Map<String, Object> lib = Json.obj(o);
            if (!rulesAllow(lib)) continue;
            String name = Json.str(lib.get("name"));
            Map<String, Object> downloads = Json.obj(lib.get("downloads"));
            if (downloads == null) continue;

            Map<String, Object> artifact = Json.obj(downloads.get("artifact"));
            if (artifact != null && seen.add(groupArtifact(name))) {
                File f = new File(paths.libraries, Json.str(artifact.get("path")));
                Http.download(Json.str(artifact.get("url")), f, Json.str(artifact.get("sha1")));
                result.classpath.add(f);
            }

            Map<String, Object> natives = Json.obj(lib.get("natives"));
            if (natives != null && natives.get(Platform.mojangOs()) != null) {
                String classifier = Json.str(natives.get(Platform.mojangOs())).replace("${arch}", "64");
                Map<String, Object> nat = Json.obj(Json.obj(downloads.get("classifiers")).get(classifier));
                if (nat != null) {
                    File f = new File(paths.libraries, Json.str(nat.get("path")));
                    Http.download(Json.str(nat.get("url")), f, Json.str(nat.get("sha1")));
                    nativeJars.add(f);
                }
            }
        }

        Map<String, Object> client = Json.obj(Json.obj(version.get("downloads")).get("client"));
        File clientJar = new File(paths.versions, MC_VERSION + "/" + MC_VERSION + ".jar");
        log.line("Downloading Minecraft " + MC_VERSION + "…");
        Progress.file("Downloading Minecraft " + MC_VERSION, 0.32f, 0.42f);
        Http.download(Json.str(client.get("url")), clientJar, Json.str(client.get("sha1")));
        result.classpath.add(clientJar);

        if (Platform.isMac() && java.isArm64()) useBundledArm64Lwjgl(result.classpath);
        prepareNatives(nativeJars, java);
        result.assetIndex = downloadAssets(version);
        result.loggingArgument = downloadLoggingConfig(version);
        log.line("Install complete.");
    }

    private Map<String, Object> versionJson() throws IOException {
        File cached = new File(paths.versions, MC_VERSION + "/" + MC_VERSION + ".json");
        Map<String, Object> manifest;
        try {
            manifest = Json.obj(Json.parse(Http.getString(MANIFEST)));
        } catch (IOException e) {
            // offline or Mojang unreachable: everything is already downloaded after the first launch
            if (!cached.isFile()) throw e;
            log.line("Couldn't reach Mojang (" + e.getMessage() + "), using the downloaded files.");
            return Json.obj(Json.parse(readFile(cached)));
        }
        for (Object o : Json.arr(manifest.get("versions"))) {
            Map<String, Object> v = Json.obj(o);
            if (MC_VERSION.equals(v.get("id"))) {
                File f = new File(paths.versions, MC_VERSION + "/" + MC_VERSION + ".json");
                Http.download(Json.str(v.get("url")), f, Json.str(v.get("sha1")));
                return Json.obj(Json.parse(readFile(f)));
            }
        }
        throw new IOException("Version " + MC_VERSION + " not found in Mojang's manifest");
    }

    /** Mojang library rules for this OS (1.8.9: LWJGL 2.9.2 on macOS, 2.9.4-nightly on Windows and Linux). */
    private static boolean rulesAllow(Map<String, Object> lib) {
        return Platform.rulesAllow(Json.arr(lib.get("rules")), false, false);
    }

    /**
     * Native Apple Silicon: Mojang only ships Intel LWJGL 2 natives for macOS, so the launcher carries an arm64
     * build made from LWJGL's own source (tools/lwjgl-arm64). Its natives go to natives-arm64/ (overlaid by
     * prepareNatives) and its Java jars replace Mojang's LWJGL jars, so Java and native code always match.
     */
    void useBundledArm64Lwjgl(List<File> classpath) throws IOException {
        File javaDir = new File(paths.nativesArm64, "java");
        javaDir.mkdirs();
        for (String n : new String[]{"liblwjgl.dylib", "openal.dylib"}) extractBundled("/arm64/" + n, new File(paths.nativesArm64, n));
        File lwjgl = new File(javaDir, "lwjgl.jar"), util = new File(javaDir, "lwjgl_util.jar");
        extractBundled("/arm64/lwjgl.jar", lwjgl);
        extractBundled("/arm64/lwjgl_util.jar", util);
        for (int i = 0; i < classpath.size(); i++) {
            String p = classpath.get(i).getPath().replace(File.separatorChar, '/');
            if (p.contains("/org/lwjgl/lwjgl/lwjgl/")) classpath.set(i, lwjgl);
            else if (p.contains("/org/lwjgl/lwjgl/lwjgl_util/")) classpath.set(i, util);
        }
        log.line("Running natively on Apple Silicon (arm64 LWJGL).");
    }

    private static void extractBundled(String resource, File dest) throws IOException {
        InputStream in = Installer.class.getResourceAsStream(resource);
        if (in == null) throw new IOException("This launcher build is missing " + resource);
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        try { Http.copy(in, buf); } finally { in.close(); }
        byte[] data = buf.toByteArray();
        if (dest.isFile() && dest.length() == data.length && java.util.Arrays.equals(data, readAllBytes(dest))) return;
        dest.getParentFile().mkdirs();
        OutputStream out = new FileOutputStream(dest);
        try { out.write(data); } finally { out.close(); }
    }

    private static byte[] readAllBytes(File f) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        InputStream in = new FileInputStream(f);
        try { Http.copy(in, buf); } finally { in.close(); }
        return buf.toByteArray();
    }

    /**
     * Extracts native libraries. LWJGL 2's official macOS natives are Intel-only, so for an arm64 Java
     * we overlay anything found in natives-arm64/ (loose .dylib/.jnilib files or a natives .jar).
     */
    private void prepareNatives(List<File> nativeJars, Platform.JavaInfo java) throws IOException {
        log.line("Preparing native libraries…");
        deleteContents(paths.natives);
        for (File jar : nativeJars) unzipNatives(jar, paths.natives);

        if (Platform.isMac() && java.isArm64()) {
            File[] overrides = paths.nativesArm64.listFiles();
            if (overrides != null) {
                for (File f : overrides) {
                    if (f.getName().endsWith(".jar") || f.getName().endsWith(".zip")) unzipNatives(f, paths.natives);
                    else if (f.isFile()) copyFile(f, new File(paths.natives, f.getName()));
                }
            }
        }

        File lwjgl = new File(paths.natives, "liblwjgl.dylib");
        if (Platform.isMac() && lwjgl.isFile()) {
            String arch = Platform.machOArch(lwjgl);
            String needed = java.isArm64() ? "arm64" : "x86_64";
            log.line("liblwjgl.dylib architecture: " + arch);
            if (!arch.contains(needed)) {
                throw new IOException(
                        "Your Java is " + java.arch + " but liblwjgl.dylib is " + arch + ".\n" +
                        (java.isArm64()
                                ? "Put arm64 LWJGL 2.9.x natives (liblwjgl.dylib, openal.dylib) in:\n  "
                                  + paths.nativesArm64 + "\nor pick an x86_64 Java 8 (runs under Rosetta) in the launcher."
                                : "Remove the files in " + paths.nativesArm64 + " or use an arm64 Java 8."));
            }
        }
    }

    String downloadAssets(Map<String, Object> version) throws Exception {
        Map<String, Object> idx = Json.obj(version.get("assetIndex"));
        String id = Json.str(idx.get("id"));
        File indexFile = new File(paths.assets, "indexes/" + id + ".json");
        Http.download(Json.str(idx.get("url")), indexFile, Json.str(idx.get("sha1")));
        Map<String, Object> objects = Json.obj(Json.obj(Json.parse(readFile(indexFile))).get("objects"));

        final List<String> hashes = new ArrayList<String>();
        long missing = 0;
        Set<String> once = new HashSet<String>();
        for (Object o : objects.values()) {
            String h = Json.str(Json.obj(o).get("hash"));
            hashes.add(h);
            Object size = Json.obj(o).get("size");
            if (size instanceof Number && once.add(h) && !new File(paths.assets, "objects/" + h.substring(0, 2) + "/" + h).isFile()) missing += ((Number) size).longValue();
        }
        log.line("Checking " + hashes.size() + " assets…");
        Progress.files("Downloading sounds and languages", 0.42f, 0.86f, missing);

        ExecutorService pool = Executors.newFixedThreadPool(16);
        final AtomicInteger done = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<Future<?>>();
        for (final String hash : hashes) {
            futures.add(pool.submit(new Callable<Void>() {
                public Void call() throws Exception {
                    String sub = hash.substring(0, 2) + "/" + hash;
                    File f = new File(paths.assets, "objects/" + sub);
                    if (!f.isFile()) Http.download(RESOURCES + sub, f, hash);
                    int n = done.incrementAndGet();
                    if (n % 500 == 0) log.line("  assets " + n + "/" + hashes.size());
                    return null;
                }
            }));
        }
        pool.shutdown();
        for (Future<?> f : futures) f.get();
        return id;
    }

    String downloadLoggingConfig(Map<String, Object> version) throws IOException {
        Map<String, Object> logging = Json.obj(version.get("logging"));
        if (logging == null) return null;
        Map<String, Object> client = Json.obj(logging.get("client"));
        Map<String, Object> file = Json.obj(client.get("file"));
        File dest = new File(paths.assets, "log_configs/" + Json.str(file.get("id")));
        Http.download(Json.str(file.get("url")), dest, Json.str(file.get("sha1")));
        return Json.str(client.get("argument")).replace("${path}", dest.getAbsolutePath());
    }

    // ---- helpers ----

    private File mavenFile(String coord) { return new File(paths.libraries, mavenPath(coord)); }

    /** group:artifact:version[:classifier] → group/path/artifact/version/artifact-version[-classifier].jar */
    static String mavenPath(String coord) {
        String[] p = coord.split(":");
        String file = p[1] + "-" + p[2] + (p.length > 3 ? "-" + p[3] : "") + ".jar";
        return p[0].replace('.', '/') + "/" + p[1] + "/" + p[2] + "/" + file;
    }

    private static String groupArtifact(String coord) {
        String[] p = coord.split(":");
        return p[0] + ":" + p[1];
    }

    static void unzipNatives(File zip, File dir) throws IOException {
        ZipInputStream in = new ZipInputStream(new FileInputStream(zip));
        try {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                if (e.isDirectory() || e.getName().startsWith("META-INF/")) continue;
                File out = new File(dir, new File(e.getName()).getName()); // flatten, never escape dir
                ByteArrayOutputStream buf = new ByteArrayOutputStream();
                Http.copy(in, buf);
                byte[] data = buf.toByteArray();
                // Windows locks a DLL while another game is using it: an identical copy is already there, so leave it
                if (out.isFile() && out.length() == data.length && java.util.Arrays.equals(data, readAllBytes(out))) continue;
                try {
                    OutputStream os = new FileOutputStream(out);
                    try { os.write(data); } finally { os.close(); }
                } catch (IOException locked) {
                    if (!out.isFile()) throw locked;
                }
            }
        } finally { in.close(); }
    }

    static void copyFile(File from, File to) throws IOException {
        InputStream in = new FileInputStream(from);
        OutputStream out = new FileOutputStream(to);
        try { Http.copy(in, out); } finally { in.close(); out.close(); }
    }

    private static void deleteContents(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) if (f.isFile()) f.delete();
    }

    static String readFile(File f) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        InputStream in = new FileInputStream(f);
        try { Http.copy(in, out); } finally { in.close(); }
        return new String(out.toByteArray(), "UTF-8");
    }
}
