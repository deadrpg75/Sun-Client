package com.vortexclient.launcher;

import java.io.*;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** Builds the java command line and starts the game with an offline account. */
final class GameLauncher {
    static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private GameLauncher() {}

    /** Same UUID the vanilla server assigns to offline players. */
    static String offlineUuid(String username) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + username).getBytes(Charset.forName("UTF-8")))
                .toString().replace("-", "");
    }

    static List<String> command(Paths paths, Installer.Result install, Settings s, Instance instance) {
        int memory = instance.memoryMb > 0 ? instance.memoryMb : s.memoryMb;
        List<String> cmd = new ArrayList<String>();
        cmd.add(s.runtimeJava());
        cmd.add("-Xms" + Math.min(memory, 1024) + "M");
        cmd.add("-Xmx" + memory + "M");
        // Low-pause GC flags that work on Java 8 and smooth out frame-time spikes.
        cmd.add("-XX:+UseG1GC");
        cmd.add("-XX:+ParallelRefProcEnabled");
        cmd.add("-XX:MaxGCPauseMillis=50");
        cmd.add("-XX:+UnlockExperimentalVMOptions");
        cmd.add("-XX:G1NewSizePercent=20");
        cmd.add("-XX:G1ReservePercent=20");
        cmd.add("-XX:G1HeapRegionSize=16M");
        cmd.add("-XX:+DisableExplicitGC");
        if (Platform.isMac()) cmd.add("-Xdock:name=Sun Client");
        cmd.add("-Djava.library.path=" + paths.natives.getAbsolutePath());
        cmd.add("-Dfml.ignoreInvalidMinecraftCertificates=true");
        cmd.add("-Dfml.ignorePatchDiscrepancies=true");
        cmd.add("-Dminecraft.launcher.brand=vortex");
        cmd.add("-Dsun.data=" + paths.base.getAbsolutePath());          // SunNet session + config for the game
        if (s.skinName != null && GameLauncher.VALID_NAME.matcher(s.skinName).matches()) cmd.add("-Dsun.skin=" + s.skinName);
        if (install.loggingArgument != null) cmd.add(install.loggingArgument);

        StringBuilder cp = new StringBuilder();
        for (File f : install.classpath) {
            if (cp.length() > 0) cp.append(File.pathSeparator);
            cp.append(f.getAbsolutePath());
        }
        cmd.add("-cp");
        cmd.add(cp.toString());
        cmd.add("net.minecraft.launchwrapper.Launch");

        String[] game = {
                "--username", s.username,
                "--version", Installer.MC_VERSION + "-forge",
                "--gameDir", instance.dir.getAbsolutePath(),
                "--assetsDir", paths.assets.getAbsolutePath(),
                "--assetIndex", install.assetIndex,
                "--uuid", offlineUuid(s.username),
                "--accessToken", "0",
                "--userProperties", "{}",
                "--userType", "legacy",
                "--tweakClass", "net.minecraftforge.fml.common.launcher.FMLTweaker",
        };
        for (String a : game) cmd.add(a);
        return cmd;
    }

    /** Starts the game and streams its output to {@code log}. Returns the exit code. */
    static int run(Paths paths, Installer.Result install, Settings s, Instance instance, Installer.Log log, Runnable onStarted) throws Exception {
        if (s.syncSettings && !instance.ownSettings) SettingsSync.pull(paths, instance, log);
        List<String> cmd = command(paths, install, s, instance);
        instance.lastPlayed = System.currentTimeMillis();
        instance.save();
        log.line("Launching " + instance.name + " as " + s.username + " (offline)…");
        Process p = new ProcessBuilder(cmd).directory(instance.dir).redirectErrorStream(true).start();
        if (onStarted != null) onStarted.run();
        BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8")));
        String line;
        while ((line = r.readLine()) != null) log.line(line);
        int code = p.waitFor();
        log.line("Game exited with code " + code);
        if (s.syncSettings && !instance.ownSettings) SettingsSync.push(paths, instance);
        return code;
    }
}
