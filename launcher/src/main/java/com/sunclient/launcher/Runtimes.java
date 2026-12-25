package com.sunclient.launcher;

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

    /**
     * An Intel (x86_64) Java of this major version for Apple Silicon, for old Minecraft versions whose LWJGL 3 has no
     * arm64 natives (1.13 to 1.18): it runs under Rosetta, like the vanilla launcher does. Kept in runtimes/java-N-x64.
     */
    static String javaX64(Paths paths, int major, Installer.Log log) throws IOException {
        File own = ownJava(paths, major + "-x64");
        if (own != null) return own.getAbsolutePath();
        return download(paths, major, true, log).getAbsolutePath();
    }

    /** The java Sun Client downloaded before, or null. */
    static File ownJava(Paths paths, int major) { return ownJava(paths, String.valueOf(major)); }

    private static File ownJava(Paths paths, String name) {
        File dir = new File(paths.runtimes, "java-" + name);
        for (String rel : new String[]{"Contents/Home/bin/java", "bin/java", "bin/java.exe"}) {
            File f = new File(dir, rel);
            if (f.isFile() && (Platform.isWindows() || f.canExecute())) return f;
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

    private static File download(Paths paths, int major, Installer.Log log) throws IOException { return download(paths, major, false, log); }

    private static File download(Paths paths, int major, boolean forceX64, Installer.Log log) throws IOException {
        String os = Platform.isMac() ? "mac" : System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win") ? "windows" : "linux";
        // Windows on ARM: Adoptium has no aarch64 JRE for every version, and LWJGL ships arm64 natives only for modern Minecraft;
        // x64 Java runs fine under Windows' emulation, so use it there
        boolean arm = !forceX64 && (Platform.isAppleSilicon() || (!os.equals("windows") && System.getProperty("os.arch").contains("aarch64")));
        String name = major + (forceX64 ? "-x64" : "");
        String arch = arm ? "aarch64" : "x64";
        String url = "https://api.adoptium.net/v3/binary/latest/" + major + "/ga/" + os + "/" + arch + "/jre/hotspot/normal/eclipse";
        paths.runtimes.mkdirs();
        File archive = new File(paths.runtimes, "java-" + name + (os.equals("windows") ? ".zip" : ".tar.gz"));
        log.line("Downloading Java " + major + " (Eclipse Temurin, " + arch + ")…");
        Progress.file("Downloading Java " + major, 0.02f, 0.15f);
        Http.download(url, archive, null);
        File tmp = new File(paths.runtimes, "java-" + name + ".extract");
        deleteTree(tmp);
        tmp.mkdirs();
        log.line("Unpacking Java " + major + "…");
        if (os.equals("windows")) {
            unzip(archive, tmp);               // Windows 10 before 1803 has no tar.exe; Java's zip reader is enough
        } else {
            Process p = new ProcessBuilder("/usr/bin/tar", "-xzf", archive.getAbsolutePath(), "-C", tmp.getAbsolutePath())
                    .redirectErrorStream(true).start();
            String out = Modrinth.readAll(p.getInputStream());
            try {
                if (p.waitFor() != 0) throw new IOException("Couldn't unpack Java " + major + ": " + out.trim());
            } catch (InterruptedException e) {
                throw new IOException(e);
            }
        }
        File[] top = tmp.listFiles();
        if (top == null || top.length == 0) throw new IOException("The Java " + major + " download was empty");
        File root = top.length == 1 && top[0].isDirectory() ? top[0] : tmp;
        File dest = new File(paths.runtimes, "java-" + name);
        deleteTree(dest);
        if (!root.renameTo(dest)) throw new IOException("Couldn't move Java " + major + " into " + dest);
        deleteTree(tmp);
        archive.delete();
        File java = ownJava(paths, name);
        if (java == null) throw new IOException("Java " + major + " was unpacked but has no bin/java");
        log.line("Java " + major + " ready.");
        return java;
    }

    /**
     * Apple Silicon: a native arm64 Java 8 for 1.8.9, so the game doesn't fall back to an Intel Java under Rosetta
     * (half the FPS, and Rosetta + Apple's GL crashed on window resizes). Adoptium has no arm64 Java 8 for macOS, so
     * this is Azul Zulu's JRE, checked against the SHA-256 Azul lists, downloaded once into runtimes/java-8-arm64.
     */
    /** An arm64 Java 8 (installed, or Azul's, downloaded once). */
    static String java8Arm64Or(Paths paths, Installer.Log log) throws IOException {
        String sys = systemJava(8);
        if (sys != null) return sys;
        return java8Arm64(paths, log);
    }

    static String java8Arm64(Paths paths, Installer.Log log) throws IOException {
        File dir = new File(paths.runtimes, "java-8-arm64");
        File own = findJava(dir, 4);
        if (own != null) return own.getAbsolutePath();
        String api = "https://api.azul.com/metadata/v1/zulu/packages/?java_version=8&os=macos&arch=aarch64&archive_type=tar.gz"
                + "&java_package_type=jre&javafx_bundled=false&latest=true&release_status=ga&availability_types=CA&include_fields=sha256_hash,size";
        String url = null, sha = null;
        for (Object o : Json.arr(Json.parse(Http.getString(api)))) {
            java.util.Map<String, Object> pkg = Json.obj(o);
            String u = Json.str(pkg.get("download_url"));
            if (u == null || u.contains("-fx-") || !u.endsWith(".tar.gz")) continue;
            url = u;
            sha = Json.str(pkg.get("sha256_hash"));
            break;
        }
        if (url == null || sha == null || !sha.matches("[0-9a-fA-F]{64}")) throw new IOException("Couldn't find a native Java 8 for Apple Silicon");
        paths.runtimes.mkdirs();
        File archive = new File(paths.runtimes, "java-8-arm64.tar.gz");
        log.line("Downloading Java 8 for Apple Silicon (Azul Zulu, arm64)…");
        Progress.file("Downloading Java 8", 0.02f, 0.15f);
        Http.download(url, archive, null);
        String got = sha256(archive);
        if (!got.equalsIgnoreCase(sha)) {
            archive.delete();
            throw new IOException("The Java 8 download didn't match its checksum");
        }
        File tmp = new File(paths.runtimes, "java-8-arm64.extract");
        deleteTree(tmp);
        tmp.mkdirs();
        log.line("Unpacking Java 8…");
        Process p = new ProcessBuilder("/usr/bin/tar", "-xzf", archive.getAbsolutePath(), "-C", tmp.getAbsolutePath()).redirectErrorStream(true).start();
        String out = Modrinth.readAll(p.getInputStream());
        try {
            if (p.waitFor() != 0) throw new IOException("Couldn't unpack Java 8: " + out.trim());
        } catch (InterruptedException e) {
            throw new IOException(e);
        }
        deleteTree(dir);
        if (!tmp.renameTo(dir)) throw new IOException("Couldn't move Java 8 into " + dir);
        archive.delete();
        File java = findJava(dir, 4);
        if (java == null) throw new IOException("Java 8 was unpacked but has no bin/java");
        log.line("Java 8 (arm64) ready.");
        return java.getAbsolutePath();
    }

    /** The first bin/java (or bin/java.exe) under this folder, at most {@code depth} folders down. */
    private static File findJava(File dir, int depth) {
        if (dir == null || !dir.isDirectory()) return null;
        for (String rel : new String[]{"bin/java", "Contents/Home/bin/java", "bin/java.exe"}) {
            File f = new File(dir, rel);
            if (f.isFile() && (Platform.isWindows() || f.canExecute())) return f;
        }
        if (depth <= 0) return null;
        File[] kids = dir.listFiles();
        if (kids == null) return null;
        java.util.Arrays.sort(kids);
        for (File k : kids) {
            if (!k.isDirectory() || k.getName().equals("legal") || k.getName().equals("lib")) continue;
            File f = findJava(k, depth - 1);
            if (f != null) return f;
        }
        return null;
    }

    private static String sha256(File f) throws IOException {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            InputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
            } finally { in.close(); }
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    /** Unpacks a zip (rejects entries that would escape the folder). */
    static void unzip(File zip, File into) throws IOException {
        String root = into.getCanonicalPath() + File.separator;
        java.util.zip.ZipFile z = new java.util.zip.ZipFile(zip);
        try {
            java.util.Enumeration<? extends java.util.zip.ZipEntry> en = z.entries();
            byte[] buf = new byte[65536];
            while (en.hasMoreElements()) {
                java.util.zip.ZipEntry e = en.nextElement();
                File out = new File(into, e.getName());
                if (!out.getCanonicalPath().startsWith(root)) throw new IOException("Bad zip entry " + e.getName());
                if (e.isDirectory()) { out.mkdirs(); continue; }
                out.getParentFile().mkdirs();
                InputStream in = z.getInputStream(e);
                OutputStream o = new FileOutputStream(out);
                try { for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n); } finally { o.close(); in.close(); }
            }
        } finally {
            z.close();
        }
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
