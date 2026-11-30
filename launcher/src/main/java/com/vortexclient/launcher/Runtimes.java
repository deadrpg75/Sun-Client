package com.vortexclient.launcher;

import java.io.*;
import java.util.Locale;

/**
 * Java for modern Minecraft (1.21.x needs Java 21). Uses a matching Java that is already installed, otherwise
 * downloads Eclipse Temurin (the JRE) for this machine from Adoptium into runtimes/java-&lt;major&gt;/.
 */
final class Runtimes {
    private Runtimes() {}

    /** Path to a java executable of exactly this major version, downloading one if needed. */
    static String java(Paths paths, int major, Installer.Log log) throws IOException {
        File own = ownJava(paths, major);
        if (own != null) return own.getAbsolutePath();
        String sys = systemJava(major);
        if (sys != null) return sys;
        return download(paths, major, log).getAbsolutePath();
    }

    /** The java Sun Client downloaded before, or null. */
    static File ownJava(Paths paths, int major) {
        File dir = new File(paths.runtimes, "java-" + major);
        for (String rel : new String[]{"Contents/Home/bin/java", "bin/java", "bin/java.exe"}) {
            File f = new File(dir, rel);
            if (f.isFile() && f.canExecute()) return f;
        }
        return null;
    }

    /** An installed Java of this major version with this machine's architecture (macOS: /usr/libexec/java_home). */
    static String systemJava(int major) {
        if (!Platform.isMac()) return null;
        try {
            Process p = new ProcessBuilder("/usr/libexec/java_home", "-v", String.valueOf(major)).redirectErrorStream(true).start();
            String out = Modrinth.readAll(p.getInputStream()).trim();
            if (p.waitFor() != 0 || out.isEmpty() || out.contains("Unable")) return null;
            File java = new File(out, "bin/java");
            if (!java.isFile()) return null;
            Platform.JavaInfo info = Platform.inspect(java.getAbsolutePath());
            if (!info.version.startsWith(major + ".") && !info.version.equals(String.valueOf(major))) return null;
            if (Platform.isAppleSilicon() && !info.isArm64()) return null;          // Rosetta would halve the FPS
            return java.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    private static File download(Paths paths, int major, Installer.Log log) throws IOException {
        String os = Platform.isMac() ? "mac" : System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win") ? "windows" : "linux";
        String arch = Platform.isAppleSilicon() || System.getProperty("os.arch").contains("aarch64") ? "aarch64" : "x64";
        String url = "https://api.adoptium.net/v3/binary/latest/" + major + "/ga/" + os + "/" + arch + "/jre/hotspot/normal/eclipse";
        paths.runtimes.mkdirs();
        File archive = new File(paths.runtimes, "java-" + major + (os.equals("windows") ? ".zip" : ".tar.gz"));
        log.line("Downloading Java " + major + " (Eclipse Temurin, " + arch + ")…");
        Http.download(url, archive, null);
        File tmp = new File(paths.runtimes, "java-" + major + ".extract");
        deleteTree(tmp);
        tmp.mkdirs();
        log.line("Unpacking Java " + major + "…");
        Process p = new ProcessBuilder(os.equals("windows")
                ? new String[]{"tar", "-xf", archive.getAbsolutePath(), "-C", tmp.getAbsolutePath()}
                : new String[]{"/usr/bin/tar", "-xzf", archive.getAbsolutePath(), "-C", tmp.getAbsolutePath()})
                .redirectErrorStream(true).start();
        String out = Modrinth.readAll(p.getInputStream());
        try {
            if (p.waitFor() != 0) throw new IOException("Couldn't unpack Java " + major + ": " + out.trim());
        } catch (InterruptedException e) {
            throw new IOException(e);
        }
        File[] top = tmp.listFiles();
        if (top == null || top.length == 0) throw new IOException("The Java " + major + " download was empty");
        File root = top.length == 1 && top[0].isDirectory() ? top[0] : tmp;
        File dest = new File(paths.runtimes, "java-" + major);
        deleteTree(dest);
        if (!root.renameTo(dest)) throw new IOException("Couldn't move Java " + major + " into " + dest);
        deleteTree(tmp);
        archive.delete();
        File java = ownJava(paths, major);
        if (java == null) throw new IOException("Java " + major + " was unpacked but has no bin/java");
        log.line("Java " + major + " ready.");
        return java;
    }

    static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] kids = f.isDirectory() ? f.listFiles() : null;
        if (kids != null) for (File k : kids) {
            // don't follow symlinks out of the folder
            try {
                if (!k.getCanonicalFile().getParentFile().equals(f.getCanonicalFile())) { k.delete(); continue; }
            } catch (IOException e) { k.delete(); continue; }
            deleteTree(k);
        }
        f.delete();
    }
}
