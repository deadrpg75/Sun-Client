package com.sunclient.launcher;

import java.io.*;
import java.util.*;

/**
 * Plain vanilla Minecraft for any version in Mojang's manifest, the way the vanilla launcher runs it: the version
 * JSON's libraries (rules applied), natives, client jar, assets and arguments (1.13+ "arguments" or the older
 * "minecraftArguments" string). The result uses the same launch command builder as the Fabric versions.
 *
 * Java: the version JSON's javaVersion.majorVersion (8 before 1.17). On Apple Silicon: versions with arm64 LWJGL
 * natives (1.19+) run natively; LWJGL 2 versions (before 1.13) use the launcher's arm64 LWJGL 2 build with a native
 * Java 8; versions in between (LWJGL 3 without arm64 natives) run on an Intel Java under Rosetta.
 */
final class VanillaInstaller {
    private final Paths paths;
    private final Installer.Log log;
    final String id;
    private Map<String, Object> json;
    /** The Java major version the version JSON asks for. */
    int javaMajor = 8;
    boolean lwjgl2, hasArm64Natives;

    VanillaInstaller(Paths paths, String id, Installer.Log log) {
        this.paths = paths;
        this.id = id;
        this.log = log;
    }

    /** Downloads the version JSON and works out which Java it needs. */
    VanillaInstaller prepare() throws IOException {
        paths.create();
        File f = new File(paths.versions, id + "/" + id + ".json");
        try {
            VersionManifest.Entry e = VersionManifest.find(paths, id);
            if (e == null) throw new IOException("Minecraft " + id + " isn't in Mojang's version list");
            log.line("Fetching version info for " + id + "…");
            Http.download(e.url, f, e.sha1);
        } catch (IOException e) {
            if (!f.isFile()) throw e;
            log.line("Couldn't reach Mojang (" + e.getMessage() + "), using the downloaded files.");
        }
        json = Json.obj(Json.parse(Installer.readFile(f)));
        Map<String, Object> jv = Json.obj(json.get("javaVersion"));
        if (jv != null && jv.get("majorVersion") != null) javaMajor = ((Number) jv.get("majorVersion")).intValue();
        for (Object o : Json.arr(json.get("libraries"))) {
            String name = Json.str(Json.obj(o).get("name"));
            if (name.startsWith("org.lwjgl.lwjgl:lwjgl:2.")) lwjgl2 = true;
            if (name.endsWith(":natives-macos-arm64")) hasArm64Natives = true;
        }
        return this;
    }

    /** Apple Silicon only: true when this version must run on an Intel Java (Rosetta). */
    boolean needsRosetta() { return Platform.isAppleSilicon() && (lwjgl2 ? awtWindow() : !hasArm64Natives); }

    /**
     * Before 1.6 the game draws into an AWT frame (launchwrapper + a vanilla tweaker, LWJGL's Display.setParent).
     * Our arm64 LWJGL 2 has no AWT canvas support (it crashed in AWTSurfaceLock), so those run under Rosetta
     * with Mojang's Intel LWJGL.
     */
    boolean awtWindow() {
        String main = Json.str(json.get("mainClass"));
        return main != null && main.startsWith("net.minecraft.launchwrapper.");
    }

    ModernInstaller.Result install(Platform.JavaInfo java) throws Exception { return install(java, false); }

    /** With fabric set, Fabric Loader's profile goes on top: its libraries first (they win), its main class and arguments. */
    ModernInstaller.Result install(Platform.JavaInfo java, boolean fabric) throws Exception {
        if (json == null) prepare();
        boolean arm64 = java.isArm64();
        ModernInstaller.Result r = new ModernInstaller.Result();
        r.versionName = id;
        r.mainClass = Json.str(json.get("mainClass"));
        r.natives = new File(paths.base, "natives-" + id + (arm64 ? "" : "-x64"));
        r.natives.mkdirs();

        Set<String> seen = new HashSet<String>();
        Map<String, Object> profile = null;
        if (fabric) {
            ModernInstaller mi = new ModernInstaller(paths, GameVersion.vanilla(id), log);
            String loader = mi.loaderVersion(id);
            if (loader == null || loader.isEmpty()) throw new IOException("Fabric Loader isn't available for Minecraft " + id + ".");
            profile = mi.fabricProfile(id, loader);
            r.loaderVersion = loader;
            r.versionName = Json.str(profile.get("id"));
            r.mainClass = Json.str(profile.get("mainClass"));
            log.line("Downloading Fabric Loader " + loader + "…");
            int at = 0;
            Progress.stage("Downloading Fabric", 0.15f, 0.2f);
            for (Object o : Json.arr(profile.get("libraries"))) {
                Progress.at(at++, Json.arr(profile.get("libraries")).size());
                Map<String, Object> lib = Json.obj(o);
                String name = Json.str(lib.get("name"));
                String repo = lib.get("url") != null ? Json.str(lib.get("url")) : "https://maven.fabricmc.net/";
                if (!repo.endsWith("/")) repo += "/";
                if (!seen.add(key(name))) continue;
                File f = new File(paths.libraries, Installer.mavenPath(name));
                Http.download(repo + Installer.mavenPath(name), f, lib.get("sha1") != null ? Json.str(lib.get("sha1")) : null);
                r.classpath.add(f);
            }
        }

        log.line("Downloading Minecraft " + id + " libraries…");
        List<File> nativeJars = new ArrayList<File>();
        int lib0 = 0, libs = Json.arr(json.get("libraries")).size();
        Progress.stage("Downloading libraries", 0.2f, 0.32f);
        for (Object o : Json.arr(json.get("libraries"))) {
            Progress.at(lib0++, libs);
            Map<String, Object> lib = Json.obj(o);
            if (!Platform.rulesAllow(Json.arr(lib.get("rules")), arm64, false)) continue;
            String name = Json.str(lib.get("name"));
            if (name.endsWith(":natives-macos") && arm64 && hasArm64Natives) continue;
            if (name.endsWith(":natives-macos-arm64") && !arm64) continue;
            if (name.endsWith(":natives-windows") && arm64) continue;
            if (name.endsWith(":natives-windows-arm64") && !arm64) continue;
            if (name.endsWith(":natives-windows-x86")) continue;
            Map<String, Object> downloads = Json.obj(lib.get("downloads"));
            if (downloads == null) continue;
            Map<String, Object> artifact = Json.obj(downloads.get("artifact"));
            if (artifact != null && seen.add(key(name))) {
                File f = new File(paths.libraries, Json.str(artifact.get("path")));
                Http.download(Json.str(artifact.get("url")), f, Json.str(artifact.get("sha1")));
                r.classpath.add(f);
                if (name.contains(":natives-")) nativeJars.add(f);        // 1.19+: natives are plain artifacts
            }
            Map<String, Object> natives = Json.obj(lib.get("natives"));        // before 1.19: natives classifiers
            if (natives != null && natives.get(Platform.mojangOs()) != null) {
                String classifier = Json.str(natives.get(Platform.mojangOs())).replace("${arch}", "64");
                Map<String, Object> cls = Json.obj(downloads.get("classifiers"));
                Map<String, Object> nat = cls == null ? null : Json.obj(cls.get(classifier));
                if (nat != null) {
                    File f = new File(paths.libraries, Json.str(nat.get("path")));
                    Http.download(Json.str(nat.get("url")), f, Json.str(nat.get("sha1")));
                    nativeJars.add(f);
                }
            }
        }

        Map<String, Object> client = Json.obj(Json.obj(json.get("downloads")).get("client"));
        File clientJar = new File(paths.versions, id + "/" + id + ".jar");
        log.line("Downloading Minecraft " + id + "…");
        Progress.file("Downloading Minecraft " + id, 0.32f, 0.42f);
        Http.download(Json.str(client.get("url")), clientJar, Json.str(client.get("sha1")));
        r.classpath.add(clientJar);

        Installer shared = new Installer(paths, log);
        if (Platform.isMac() && arm64 && lwjgl2) shared.useBundledArm64Lwjgl(r.classpath);
        log.line("Preparing native libraries…");
        for (File jar : nativeJars) Installer.unzipNatives(jar, r.natives);
        if (Platform.isMac() && arm64 && lwjgl2) {
            File[] over = paths.nativesArm64.listFiles();
            if (over != null) for (File f : over) if (f.isFile()) Installer.copyFile(f, new File(r.natives, f.getName()));
        }
        r.assetIndex = shared.downloadAssets(json);
        r.loggingArgument = shared.downloadLoggingConfig(json);

        Map<String, Object> args = Json.obj(json.get("arguments"));
        if (args != null) {
            addArgs(r.jvmArgs, Json.arr(args.get("jvm")), arm64);
            addArgs(r.gameArgs, Json.arr(args.get("game")), arm64);
        } else {                                                      // before 1.13: one string, no JVM arguments
            r.jvmArgs.add("-Djava.library.path=${natives_directory}");
            if (Platform.isMac()) r.jvmArgs.add("-XstartOnFirstThread");
            r.jvmArgs.add("-cp");
            r.jvmArgs.add("${classpath}");
            for (String a : Json.str(json.get("minecraftArguments")).trim().split("\\s+")) r.gameArgs.add(a);
        }
        if (profile != null) {
            Map<String, Object> fArgs = Json.obj(profile.get("arguments"));
            if (fArgs != null) {
                addArgs(r.jvmArgs, Json.arr(fArgs.get("jvm")), arm64);
                addArgs(r.gameArgs, Json.arr(fArgs.get("game")), arm64);
            }
        }
        log.line("Install complete (Minecraft " + id + (fabric ? ", Fabric Loader " + r.loaderVersion : ", vanilla") + ").");
        return r;
    }

    private static String key(String coord) {
        String[] p = coord.split(":");
        return p[0] + ":" + p[1] + (p.length > 3 ? ":" + p[3] : "");
    }

    private static void addArgs(List<String> out, List<Object> args, boolean arm64) {
        if (args == null) return;
        for (Object o : args) {
            if (o instanceof String) { out.add((String) o); continue; }
            Map<String, Object> a = Json.obj(o);
            if (a == null || !Platform.rulesAllow(Json.arr(a.get("rules")), arm64, false)) continue;
            Object v = a.get("value");
            if (v instanceof String) out.add((String) v);
            else for (Object x : Json.arr(v)) out.add(Json.str(x));
        }
    }
}
