package com.sunclient.launcher;

import java.io.*;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** Builds the java command line and starts the game with the selected Microsoft or offline account. */
final class GameLauncher {
    static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private GameLauncher() {}

    /** Same UUID the vanilla server assigns to offline players. */
    static String offlineUuid(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(Charset.forName("UTF-8")))
                .toString().replace("-", "");
    }

    static List<String> command(Paths paths, Installer.Result install, Settings s, Instance instance) {
        return command(paths, install, s.runtimeJava(), s, instance);
    }

    static List<String> command(Paths paths, Installer.Result install, String java, Settings s, Instance instance) {
        HardwareProfile hw = HardwareProfile.get(paths);
        // An instance's own choice wins; "Default" = the launcher's setting, capped by the hardware profile so a
        // 4 / 8 GB computer doesn't give 1.8.9 a heap it has to swap for. -Dsun.heap=N (MB) overrides (benchmarks).
        int memory = Integer.getInteger("sun.heap", instance.memoryMb > 0 ? instance.memoryMb : Math.min(s.memoryMb, hw.legacyHeapMb()));
        Accounts.Session ses = session(s);
        List<String> cmd = new ArrayList<String>();
        cmd.add(Platform.gameJava(java));
        Platform.preferDedicatedGpu(Platform.gameJava(java), s.dedicatedGpu);
        cmd.add("-Xms" + Math.min(memory, 1024) + "M");
        cmd.add("-Xmx" + memory + "M");
        // Java 8 GC flags per hardware profile (HardwareProfile.legacyGcFlags; measurements in docs/PERF.md)
        cmd.addAll(hw.legacyGcFlags());
        // test hook: extra JVM flags for the game only (JFR, GC experiments), separated by spaces or "|";
        // JAVA_TOOL_OPTIONS would reach the launcher too
        String extra = System.getProperty("sun.jvmArgs", "").trim();
        if (!extra.isEmpty()) for (String x : extra.split("[\\s|]+")) cmd.add(x);
        if (Platform.isMac()) cmd.add("-Xdock:name=Sun Client");
        if (Platform.isWindows()) {
            // Mojang's flag: Intel's driver picks its fast path for a process called javaw.exe with this in its arguments
            cmd.add("-XX:HeapDumpPath=MojangTricksIntelDriversForPerformance_javaw.exe_minecraft.exe.heapdump");
            cmd.add("-Dfile.encoding=UTF-8");        // Java 8 would use the ANSI code page for configs and chat logs
        }
        cmd.add("-Djava.library.path=" + paths.natives.getAbsolutePath());
        if (!install.legacyFabric) {
            cmd.add("-Dfml.ignoreInvalidMinecraftCertificates=true");
            cmd.add("-Dfml.ignorePatchDiscrepancies=true");
        }
        cmd.add("-Dminecraft.launcher.brand=sun");
        cmd.add("-Dsun.data=" + paths.base.getAbsolutePath());          // SunNet session + config for the game
        browser(cmd, instance);
        if (s.findFps) cmd.add("-Dsun.fpsfind=true");                    // "Find my best settings"
        if (s.modSweep) cmd.add("-Dsun.modsweep=true");                  // "Test all mods"
        if (s.skinName != null && GameLauncher.VALID_NAME.matcher(s.skinName).matches()) cmd.add("-Dsun.skin=" + s.skinName);
        if (install.loggingArgument != null) cmd.add(install.loggingArgument);

        StringBuilder cp = new StringBuilder();
        for (File f : install.classpath) {
            if (cp.length() > 0) cp.append(File.pathSeparator);
            cp.append(f.getAbsolutePath());
        }
        cmd.add("-cp");
        cmd.add(cp.toString());
        cmd.add(install.mainClass);

        String[] game = {
                "--username", ses.name,
                "--version", Installer.MC_VERSION + (install.legacyFabric ? "-legacyfabric" : "-forge"),
                "--gameDir", instance.dir.getAbsolutePath(),
                "--assetsDir", paths.assets.getAbsolutePath(),
                "--assetIndex", install.assetIndex,
                "--uuid", ses.uuid,
                "--accessToken", ses.token,
                "--userProperties", "{}",
                "--userType", ses.online() ? "msa" : "legacy",
        };
        for (String a : game) cmd.add(a);
        if (!install.legacyFabric) { cmd.add("--tweakClass"); cmd.add("net.minecraftforge.fml.common.launcher.FMLTweaker"); }
        String[] join = server(s.joinServer);
        if (join == null && s.openWorld != null) cmd.add(cmd.indexOf("-cp"), "-Dsun.openWorld=" + s.openWorld);   // the mod opens it
        if (join != null) { cmd.add("--server"); cmd.add(join[0]); cmd.add("--port"); cmd.add(join[1]); }   // 1.8.9 joins after loading
        // test hook: extra game arguments for 1.8.9 (e.g. "--width|1470|--height|923" to bench at a real window size)
        for (String a : System.getProperty("sun.gameArgs", "").split("\\|")) if (!a.trim().isEmpty()) cmd.add(a.trim());
        return cmd;
    }

    /**
     * Modern versions (1.21.x + Fabric): the version JSON's own argument templates, with the placeholders filled in.
     * JVM flags favour smooth frame times on Java 21: G1 with short pauses, no explicit GC, pre-sized young gen.
     */
    static List<String> modernCommand(Paths paths, ModernInstaller.Result r, String java, Settings s, Instance instance) {
        int memory = instance.memoryMb > 0 ? instance.memoryMb : s.memoryMb;
        Accounts.Session ses = session(s);
        java.util.Map<String, String> vars = new java.util.HashMap<String, String>();
        StringBuilder cp = new StringBuilder();
        for (File f : r.classpath) {
            if (cp.length() > 0) cp.append(File.pathSeparator);
            cp.append(f.getAbsolutePath());
        }
        vars.put("classpath", cp.toString());
        vars.put("natives_directory", r.natives.getAbsolutePath());
        vars.put("launcher_name", "sunclient");
        vars.put("launcher_version", LauncherWindow.VERSION);
        vars.put("auth_player_name", ses.name);
        vars.put("version_name", r.versionName);
        vars.put("game_directory", instance.dir.getAbsolutePath());
        vars.put("assets_root", paths.assets.getAbsolutePath());
        vars.put("assets_index_name", r.assetIndex);
        vars.put("auth_uuid", ses.uuid);
        vars.put("auth_access_token", ses.token);
        vars.put("clientid", "0");
        vars.put("auth_xuid", "0");
        vars.put("user_type", ses.online() ? "msa" : "legacy");
        vars.put("version_type", "release");
        vars.put("user_properties", "{}");
        vars.put("game_assets", paths.assets.getAbsolutePath());          // versions before 1.7
        vars.put("auth_session", ses.token);

        List<String> cmd = new ArrayList<String>();
        cmd.add(Platform.gameJava(java));
        Platform.preferDedicatedGpu(Platform.gameJava(java), s.dedicatedGpu);
        cmd.add("-Xms" + Math.min(memory, 2048) + "M");
        cmd.add("-Xmx" + memory + "M");
        // test hook: extra JVM flags for the game only (see the 1.8.9 command)
        String extraArgs = System.getProperty("sun.jvmArgs", "").trim();
        if (!extraArgs.isEmpty()) for (String x : extraArgs.split("[\\s|]+")) cmd.add(x);
        cmd.add("-XX:+UseG1GC");
        cmd.add("-XX:+ParallelRefProcEnabled");
        cmd.add("-XX:MaxGCPauseMillis=40");
        cmd.add("-XX:+UnlockExperimentalVMOptions");
        // the part for new objects: about 1 GB at most, however much memory is allowed. As a share of 8 GB it went through
        // 2.4 GB of fresh memory between two clean-ups, and a 16 GB computer began to compress and swap: choppy
        cmd.add("-XX:G1NewSizePercent=" + Math.max(5, Math.min(30, 700 * 100 / Math.max(1, memory))));
        cmd.add("-XX:G1MaxNewSizePercent=" + Math.max(8, Math.min(40, 1100 * 100 / Math.max(1, memory))));
        cmd.add("-XX:G1HeapRegionSize=8M");
        cmd.add("-XX:G1ReservePercent=20");
        cmd.add("-XX:G1MixedGCCountTarget=4");
        cmd.add("-XX:InitiatingHeapOccupancyPercent=15");
        cmd.add("-XX:SurvivorRatio=32");
        cmd.add("-XX:+PerfDisableSharedMem");
        cmd.add("-XX:+DisableExplicitGC");
        cmd.add("-XX:+AlwaysActAsServerClassMachine");
        if (Platform.isMac()) cmd.add("-Xdock:name=Sun Client");
        if (Platform.isWindows()) {        // Java 21 still prints in the console code page on Windows; the launcher reads UTF-8
            cmd.add("-Dstdout.encoding=UTF-8");
            cmd.add("-Dstderr.encoding=UTF-8");
        }
        cmd.add("-Dsun.data=" + paths.base.getAbsolutePath());
        browser(cmd, instance);
        if (instance.modern() && r.mainClass.contains("fabric")) liveMods(cmd, paths);
        if (s.skinName != null && VALID_NAME.matcher(s.skinName).matches()) cmd.add("-Dsun.skin=" + s.skinName);
        for (String a : r.jvmArgs) cmd.add(fill(a, vars));
        // no Mojang log config here: it only makes the log XML for Mojang's launcher; 1.21's own log4j is patched
        // the version JSON ends its JVM args with -cp ${classpath}; the main class follows them
        cmd.add(r.mainClass);
        for (String a : r.gameArgs) cmd.add(fill(a, vars));
        String[] join = server(s.joinServer);
        if (join != null) { cmd.add("--quickPlayMultiplayer"); cmd.add(join[0] + ":" + join[1]); }
        else if (s.openWorld != null) { cmd.add("--quickPlaySingleplayer"); cmd.add(s.openWorld); }   // 1.20+ Quick Play
        // test hook: extra game arguments (e.g. "--width|1470|--height|923" to bench at a real window size)
        for (String a : System.getProperty("sun.gameArgs", "").split("\\|")) if (!a.trim().isEmpty()) cmd.add(a.trim());
        return cmd;
    }

    private static String fill(String template, java.util.Map<String, String> vars) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < template.length()) {
            int a = template.indexOf("${", i);
            if (a < 0) { out.append(template.substring(i)); break; }
            int b = template.indexOf('}', a);
            if (b < 0) { out.append(template.substring(i)); break; }
            out.append(template, i, a);
            String v = vars.get(template.substring(a + 2, b));
            out.append(v != null ? v : "");
            i = b + 1;
        }
        return out.toString();
    }

    /**
     * Installs whatever the instance's version needs and starts it: Forge 1.8.9 on Java 8, or Fabric on the
     * modern version's Java (found or downloaded by Runtimes). Returns the game's exit code.
     */
    /** The account to launch with (set by launch(); offline from the username otherwise, e.g. in tests). */
    static Accounts.Session session(Settings s) {
        return s.session != null ? s.session : Accounts.Session.offline(s.username);
    }

    /** "host" / "host:port" → {host, port}; null when there is no server to join. */
    static String[] server(String address) {
        if (address == null || address.trim().isEmpty()) return null;
        String a = address.trim();
        int c = a.lastIndexOf(':');
        if (c > 0 && a.indexOf(':') == c && a.substring(c + 1).matches("\\d{1,5}")) return new String[]{a.substring(0, c), a.substring(c + 1)};
        return new String[]{a, "25565"};
    }

    static int launch(Paths paths, Settings s, Instance instance, Installer.Log log, Runnable onStarted) throws Exception {
        s.session = s.accounts.session(s, log);
        if (Opening.locked(s.accounts.selected())) throw new java.io.IOException("Sun Client opens on " + Opening.WHEN + ".");
        GameVersion v = instance.game();
        Restart.take(paths);                                         // an old note must not restart this game
        Modrinth.removeLeftovers(instance.mods());
        Removal.finish(instance, log);
        SettingsReset.run(paths, s, new Instances(paths));
        MaxFps.updateOld(paths, new Instances(paths), s);
        Addons.installBundledMod(paths, instance, log);
        if (s.updateMods && !s.findFps && !s.modSweep) {
            LoaderMods.sort(instance, log);                      // 1.8.9: mods for the other loader aren't up for an update
            ModUpdates.update(instance, log, false);
        }
        if (v.plain()) return start(paths, modernCommand(paths, vanillaInstall(paths, v.id, log, v.plainFabric), lastJava, s, instance), s, instance, log, onStarted);
        if (!v.modern()) {
            if (!instance.loader.equals(s.lastLoader)) { s.lastLoader = instance.loader; s.save(); }
            Instance.preferredLoader = s.lastLoader;
            LoaderMods.prepare(instance, log);                  // mods for the other loader set aside, OptiFabric for OptiFine
            String java = legacyJava(paths, s, log);
            Platform.JavaInfo info = Platform.inspect(java);
            log.line("Using " + info);
            if (!info.isJava8()) throw new IllegalStateException("1.8.9 needs Java 8, this is Java " + info.version);
            Installer.Result result = new Installer(paths, log).install(info, instance.legacyFabric());
            return start(paths, command(paths, result, java, s, instance), s, instance, log, onStarted);
        }
        String java = Runtimes.java(paths, v.java, log);
        Platform.JavaInfo info = Platform.inspect(java);
        log.line("Using " + info);
        ModernInstaller.Result r = new ModernInstaller(paths, v, log).install(info.isArm64());
        return runModern(paths, r, java, s, instance, log, onStarted);
    }

    /** Lets the game open Modrinth / CurseForge itself: it loads GameBrowser from this jar. */
    /** Lets the game add and remove mods while it runs (see com.sunclient.live in the 1.21.11 / 26.4 mod). */
    private static void liveMods(List<String> cmd, Paths paths) {
        File jar = new File(paths.cache, "sun-agent-" + LauncherWindow.VERSION + ".jar");
        try (InputStream in = GameLauncher.class.getResourceAsStream("/sun-agent.jar")) {
            if (in == null) return;
            java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) b.write(buf, 0, n);
            if (!jar.isFile() || !java.util.Arrays.equals(java.nio.file.Files.readAllBytes(jar.toPath()), b.toByteArray())) {
                jar.getParentFile().mkdirs();
                java.nio.file.Files.write(jar.toPath(), b.toByteArray());
            }
        } catch (IOException e) { if (!jar.isFile()) return; }     // in use by a running game: the same version
        cmd.add("-XX:+IgnoreUnrecognizedVMOptions");
        cmd.add("-XX:+AllowRedefinitionToAddDeleteMethods");
        cmd.add("-javaagent:" + jar.getAbsolutePath());
    }

    /** Our .app tells macOS what hearing the music is for (Skybeat); without that text macOS refuses, so the game doesn't try. */
    private static boolean saysWhyItListens(File jar) {
        try {
            File plist = new File(jar.getParentFile().getParentFile(), "Info.plist");
            return plist.isFile() && new String(java.nio.file.Files.readAllBytes(plist.toPath()), "UTF-8").contains("NSAudioCaptureUsageDescription");
        } catch (Exception e) { return false; }
    }

    private static void browser(List<String> cmd, Instance instance) {
        try {
            File jar = new File(GameLauncher.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (!jar.isFile()) return;                         // running from classes
            cmd.add("-Dsun.launcherJar=" + jar.getAbsolutePath());
            cmd.add("-Dsun.instance=" + instance.id);
            if (saysWhyItListens(jar)) cmd.add("-Dsun.audioOk=true");
            String api = System.getProperty("sun.modrinth.api");
            if (api != null) cmd.add("-Dsun.modrinth.api=" + api);
        } catch (Exception ignored) {}                         // no Browse page then
    }

    private static String lastJava;

    /**
     * Installs a vanilla version and picks its Java (see VanillaInstaller for Apple Silicon): the version's own
     * major version, native where LWJGL allows it, Intel under Rosetta otherwise. Sets lastJava.
     */
    static ModernInstaller.Result vanillaInstall(Paths paths, String id, Installer.Log log) throws Exception {
        return vanillaInstall(paths, id, log, false);
    }

    /** Same, with Fabric Loader on top when fabric is set. */
    static ModernInstaller.Result vanillaInstall(Paths paths, String id, Installer.Log log, boolean fabric) throws Exception {
        VanillaInstaller vi = new VanillaInstaller(paths, id, log).prepare();
        String java;
        if (vi.needsRosetta()) {
            log.line("Minecraft " + id + " can't run natively on Apple Silicon; it runs on an Intel Java under Rosetta.");
            java = Runtimes.javaX64(paths, vi.javaMajor, log);
        } else if (Platform.isAppleSilicon() && vi.javaMajor == 8) {
            java = Runtimes.java8Arm64Or(paths, log);
        } else {
            java = Runtimes.java(paths, vi.javaMajor, log);
        }
        Platform.JavaInfo info = Platform.inspect(java);
        log.line("Using " + info);
        lastJava = java;
        return vi.install(info, fabric);
    }

    /**
     * Java 8 for 1.8.9. macOS: the one in Settings (x86_64 or native arm64). Windows / Linux: the one in Settings if it
     * is a 64-bit Java 8, otherwise Sun Client's own Temurin 8 (downloaded once into runtimes/java-8).
     */
    static String legacyJava(Paths paths, Settings s, Installer.Log log) throws IOException {
        String java = s.runtimeJava();
        if (Platform.isMac()) {
            boolean have = java != null && !java.isEmpty() && Platform.runnable(java);
            if (!have) {
                // a fresh Mac: no Java 8 at all. Download one instead of sending people to a website.
                log.line("No Java 8 on this Mac: downloading one for Minecraft 1.8.9 (once)...");
                if (Platform.isAppleSilicon()) {
                    try { return Runtimes.java8Arm64(paths, log); }
                    catch (IOException e) { log.line("Couldn't get a native Java 8 (" + e.getMessage() + "), trying an Intel one"); }
                    return Runtimes.javaX64(paths, 8, log);
                }
                return Runtimes.java(paths, 8, log);
            }
            if (!s.nativeArm64 || !Platform.isAppleSilicon() || (isArm64(java) && !Boolean.getBoolean("sun.java8.download"))) return java;
            // no arm64 Java 8 installed: get one rather than running the game under Rosetta
            try {
                return Runtimes.java8Arm64(paths, log);
            } catch (IOException e) {
                log.line("Couldn't get a native Java 8 (" + e.getMessage() + "), using " + java + " under Rosetta");
                return java;
            }
        }
        if (Platform.runnable(java)) {
            try {
                Platform.JavaInfo info = Platform.inspect(java);
                if (info.isJava8() && info.is64Bit()) return java;
                log.line("Skipping " + java + " (" + info + "): 1.8.9 needs a 64-bit Java 8");
            } catch (IOException e) {
                log.line("Skipping " + java + ": " + e.getMessage());
            }
        }
        return Runtimes.java(paths, 8, log);
    }

    private static boolean isArm64(String java) {
        try { return java != null && !java.isEmpty() && "arm64".equals(Platform.machOArch(new java.io.File(java))); }
        catch (IOException e) { return false; }
    }

    /** Starts a modern (Fabric) instance. */
    static int runModern(Paths paths, ModernInstaller.Result r, String java, Settings s, Instance instance, Installer.Log log, Runnable onStarted) throws Exception {
        return start(paths, modernCommand(paths, r, java, s, instance), s, instance, log, onStarted);
    }

    /** Starts the game and streams its output to {@code log}. Returns the exit code. */
    static int run(Paths paths, Installer.Result install, Settings s, Instance instance, Installer.Log log, Runnable onStarted) throws Exception {
        return start(paths, command(paths, install, s, instance), s, instance, log, onStarted);
    }

    /** The game that runs now, null when none does. */
    static volatile Process game;

    private static int start(Paths paths, List<String> cmd, Settings s, Instance instance, Installer.Log log, Runnable onStarted) throws Exception {
        Progress.stage("Starting the game", 1, 1);
        game = null;
        AccountData.use(s, instance, log);
        if (s.syncSettings && !instance.ownSettings) SettingsSync.pull(paths, instance, log);
        java.util.Map<String, byte[]> before = s.modSweep ? SettingsSync.snapshot(instance) : null;
        instance.lastPlayed = System.currentTimeMillis();
        instance.save();
        Accounts.Session ses = session(s);
        log.line("Launching " + instance.name + " as " + ses.name + (ses.online() ? " (Microsoft account)…" : " (offline)…"));
        log.line("Hardware: " + HardwareProfile.get(paths).summary());
        if (Platform.isWindows()) {
            String gpu = Platform.gpuPreference(cmd.get(0));
            log.line("Graphics for " + cmd.get(0) + ": " + ("GpuPreference=2;".equals(gpu) ? "high performance (dedicated GPU)"
                    : "GpuPreference=1;".equals(gpu) ? "power saving (integrated GPU)" : "chosen by Windows"));
        }
        Process p = new ProcessBuilder(cmd).directory(instance.dir).redirectErrorStream(true).start();
        game = p;
        GameSession.began(paths, instance, p);
        if (onStarted != null) onStarted.run();
        Stats stats = Stats.get(paths);
        stats.begin(instance);
        int code;
        long began = System.currentTimeMillis();
        java.util.ArrayDeque<String> tail = new java.util.ArrayDeque<String>();
        String crashFile = null;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8")));
            String line;
            while ((line = r.readLine()) != null) {
                log.line(line); stats.line(instance, line);
                tail.addLast(line); if (tail.size() > 400) tail.removeFirst();
                int at = line.indexOf("Crash report saved to:");
                if (at >= 0) crashFile = line.substring(at + 22).replace("#@!@#", "").trim();
            }
            code = p.waitFor();
        } finally {
            game = null;
            stats.end(instance);
        }
        log.line("Game exited with code " + code);
        ModUpdates.played(instance, code, System.currentTimeMillis() - began, log);
        crashCopied = code != 0 && copyCrash(crashFile, tail, log);
        if (before != null) {                                   // the sweep turns every mod on and off: undo that
            SettingsSync.restore(instance, before);
            Runtimes.deleteTree(new File(instance.dir, "saves/sun-modsweep"));
            File[] shots = new File(instance.dir, "screenshots").listFiles();
            if (shots != null) for (File f : shots) if (f.getName().startsWith("sweep-")) f.delete();
        }
        if (s.syncSettings && !instance.ownSettings) SettingsSync.push(paths, instance);
        GameSession.ended(paths);
        return code;
    }

    /** After a crash: the crash report (or the last console lines) goes to the clipboard, so it can be pasted straight away. */
    /** The last game crash was copied to the clipboard (shown in the launcher's status line). */
    static volatile boolean crashCopied;

    private static boolean copyCrash(String crashFile, java.util.Collection<String> tail, Installer.Log log) {
        try {
            String text = null;
            if (crashFile != null) {
                File f = new File(crashFile);
                if (f.isFile()) text = new String(java.nio.file.Files.readAllBytes(f.toPath()), Charset.forName("UTF-8"));
            }
            if (text == null) {
                StringBuilder b = new StringBuilder();
                for (String l : tail) b.append(l).append('\n');
                text = b.toString();
            }
            java.awt.Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new java.awt.datatransfer.StringSelection(text), null);
            log.line(crashFile != null ? "Crash report copied to the clipboard (" + crashFile + ")."
                    : "Crash log (last " + tail.size() + " lines) copied to the clipboard.");
            return true;
        } catch (Throwable e) {
            log.line("Couldn't copy the crash log: " + e);
            return false;
        }
    }
}
