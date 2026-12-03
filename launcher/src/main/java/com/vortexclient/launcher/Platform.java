package com.vortexclient.launcher;

import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.nio.charset.Charset;

/** Everything that differs between macOS, Windows and Linux: Java discovery, Mojang's OS rules, Trash, folders. */
final class Platform {
    private Platform() {}

    private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);

    static boolean isMac() { return OS.contains("mac"); }

    static boolean isWindows() { return OS.startsWith("windows"); }

    static boolean isLinux() { return !isMac() && !isWindows(); }

    /** The OS name Mojang's version JSONs use in their rules and natives: "osx", "windows" or "linux". */
    static String mojangOs() { return isMac() ? "osx" : isWindows() ? "windows" : "linux"; }

    /** What the bin to put things back from is called here. */
    static String trashName() { return isWindows() ? "Recycle Bin" : "Trash"; }

    /** Info about the Java that will run the game (not necessarily the one running the launcher). */
    static final class JavaInfo {
        final String path, version, arch;
        JavaInfo(String path, String version, String arch) { this.path = path; this.version = version; this.arch = arch; }
        boolean isJava8() { return version.startsWith("1.8"); }
        boolean isArm64() { return arch.equals("aarch64") || arch.equals("arm64"); }
        /** A 64-bit Intel/AMD Java (what LWJGL 2's Windows and Linux natives need for big heaps). */
        boolean isX64() { return arch.equals("amd64") || arch.equals("x86_64"); }
        boolean is64Bit() { return isX64() || isArm64(); }
        @Override public String toString() { return "Java " + version + " (" + arch + ") at " + path; }
    }

    /** Runs {@code java -XshowSettings:properties -version} and reads java.version and os.arch. */
    static JavaInfo inspect(String javaPath) throws IOException {
        Process p = new ProcessBuilder(consoleJava(javaPath), "-XshowSettings:properties", "-version").redirectErrorStream(true).start();
        BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8")));
        String version = "?", arch = "?", line;
        while ((line = r.readLine()) != null) {
            line = line.trim();
            if (line.startsWith("java.version = ")) version = line.substring(15).trim();
            else if (line.startsWith("os.arch = ")) arch = line.substring(10).trim();
        }
        try { p.waitFor(); } catch (InterruptedException ignored) {}
        return new JavaInfo(javaPath, version, arch);
    }

    /** Windows: java.exe for a javaw.exe (javaw has no console, so its version output is unreliable). */
    static String consoleJava(String java) {
        if (!isWindows() || java == null) return java;
        File f = new File(java);
        if (f.getName().equalsIgnoreCase("javaw.exe")) {
            File c = new File(f.getParentFile(), "java.exe");
            if (c.isFile()) return c.getAbsolutePath();
        }
        return java;
    }

    /**
     * The executable the game runs on. Windows: javaw.exe (no console window, and the process name Intel's driver
     * looks for together with the MojangTricksIntelDriversForPerformance flag). Elsewhere the java given.
     */
    static String gameJava(String java) {
        if (!isWindows() || java == null) return java;
        File f = new File(java);
        if (f.getName().equalsIgnoreCase("java.exe")) {
            File w = new File(f.getParentFile(), "javaw.exe");
            if (w.isFile()) return w.getAbsolutePath();
        }
        return java;
    }

    /** True for a file that runs as Java here (Windows doesn't keep an executable bit). */
    static boolean runnable(String path) {
        if (path == null || path.isEmpty()) return false;
        File f = new File(path);
        return f.isFile() && (isWindows() || f.canExecute());
    }

    /**
     * Finds a Java 8 for the game. macOS: Minecraft 1.8.9's official LWJGL natives are Intel-only, so an x86_64 Java
     * (runs under Rosetta) is preferred; an arm64 one is only returned when nothing else exists. Windows: a 64-bit
     * Java 8 (installed JDKs/JREs, or the one the official Minecraft Launcher keeps). Null if none: the launcher then
     * downloads its own (see Runtimes).
     */
    static String findJava8() {
        if (isWindows()) return findJava8Windows();
        if (!isMac()) return null;
        List<String> found = new ArrayList<String>();
        for (String arch : new String[]{"x86_64", "arm64"}) {
            try {
                Process p = new ProcessBuilder("/usr/libexec/java_home", "-v", "1.8", "-a", arch).redirectErrorStream(true).start();
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8")));
                String home = r.readLine();
                if (p.waitFor() == 0 && home != null) {
                    File java = new File(home.trim(), "bin/java");
                    if (java.canExecute()) found.add(java.getAbsolutePath());
                }
            } catch (Exception ignored) {}
        }
        // JDKs that were unzipped rather than installed (java_home doesn't list those), e.g. Zulu 8 in Downloads
        String userHome = System.getProperty("user.home");
        String[] roots = {userHome + "/Downloads", userHome + "/Library/Java/JavaVirtualMachines", "/Library/Java/JavaVirtualMachines", userHome + "/Applications"};
        for (String root : roots) {
            File[] dirs = new File(root).listFiles();
            if (dirs == null) continue;
            Arrays.sort(dirs);
            for (File d : dirs) {
                String n = d.getName().toLowerCase();
                if (!(n.contains("jdk8") || n.contains("jre8") || n.contains("1.8") || n.contains("zulu8") || n.contains("zulu-8"))) continue;
                for (String sub : new String[]{"Contents/Home/bin/java", "bin/java", "Contents/Home/jre/bin/java"}) {
                    File java = new File(d, sub);
                    if (java.canExecute() && !found.contains(java.getAbsolutePath())) found.add(java.getAbsolutePath());
                }
            }
        }
        for (String java : found) {
            try {
                if ("x86_64".equals(machOArch(new File(java)))) return java;
            } catch (IOException ignored) {}
        }
        return found.isEmpty() ? null : found.get(0);
    }

    /** Installed 64-bit Java 8s on Windows: vendor folders under Program Files, then the Minecraft Launcher's own. */
    private static String findJava8Windows() {
        List<File> dirs = new ArrayList<File>();
        String[] programFiles = {System.getenv("ProgramW6432"), System.getenv("ProgramFiles"), "C:\\Program Files"};
        String[] vendors = {"Eclipse Adoptium", "Java", "Zulu", "Amazon Corretto", "BellSoft", "AdoptOpenJDK", "Semeru", "Eclipse Foundation", "Microsoft"};
        for (String pf : programFiles) {
            if (pf == null) continue;
            for (String v : vendors) {
                File[] kids = new File(pf, v).listFiles();
                if (kids == null) continue;
                Arrays.sort(kids);
                for (int i = kids.length - 1; i >= 0; i--) {             // newest update first
                    String n = kids[i].getName().toLowerCase(Locale.ROOT);
                    if (n.contains("1.8") || n.contains("-8") || n.contains("jdk8") || n.contains("jre8") || n.contains("zulu8")) {
                        dirs.add(kids[i]);
                        dirs.add(new File(kids[i], "jre"));
                    }
                }
            }
        }
        // the official launcher keeps Java 8 for old versions (jre-legacy): the classic install and the Microsoft Store one
        String appData = System.getenv("APPDATA"), local = System.getenv("LOCALAPPDATA");
        if (appData != null) dirs.add(new File(appData, ".minecraft\\runtime\\jre-legacy\\windows-x64\\jre-legacy"));
        if (local != null) dirs.add(new File(local, "Packages\\Microsoft.4297127D64EC6_8wekyb3d8bbwe\\LocalCache\\Local\\runtime\\jre-legacy\\windows-x64\\jre-legacy"));
        for (File d : dirs) {
            File java = new File(d, "bin\\java.exe");
            if (!java.isFile()) continue;
            try {
                JavaInfo info = inspect(java.getAbsolutePath());
                if (info.isJava8() && info.isX64()) return java.getAbsolutePath();
            } catch (Exception ignored) {}
        }
        return null;
    }

    private static Boolean appleSilicon;

    /** True on Apple Silicon, even when this launcher itself runs under Rosetta. */
    static boolean isAppleSilicon() {
        if (appleSilicon == null) {
            appleSilicon = false;
            if (isMac()) {
                try {
                    Process p = new ProcessBuilder("sysctl", "-n", "hw.optional.arm64").redirectErrorStream(true).start();
                    String out = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8"))).readLine();
                    appleSilicon = p.waitFor() == 0 && out != null && out.trim().equals("1");
                } catch (Exception ignored) {}
            }
        }
        return appleSilicon;
    }

    /** True on an ARM64 Windows PC, even when this launcher runs as x64 under emulation. */
    static boolean isWindowsArm64() {
        if (!isWindows()) return false;
        String a = System.getenv("PROCESSOR_ARCHITEW6432"), b = System.getenv("PROCESSOR_ARCHITECTURE");
        return "ARM64".equalsIgnoreCase(a) || "ARM64".equalsIgnoreCase(b) || System.getProperty("os.arch", "").equals("aarch64");
    }

    /** An arm64 Java 8 JDK for native play, preferring full JDKs (Zulu etc.) over Oracle's browser-plugin JRE. */
    static String findJava8Arm64() {
        if (!isMac()) return null;
        String home = System.getProperty("user.home");
        List<String> found = new ArrayList<String>();
        for (String root : new String[]{"/Library/Java/JavaVirtualMachines", home + "/Library/Java/JavaVirtualMachines", home + "/Downloads", home + "/Applications"}) {
            File[] dirs = new File(root).listFiles();
            if (dirs == null) continue;
            Arrays.sort(dirs);
            for (File d : dirs) {
                for (String sub : new String[]{"Contents/Home/bin/java", "bin/java"}) {
                    File java = new File(d, sub);
                    if (java.canExecute()) found.add(java.getAbsolutePath());
                }
            }
        }
        try {
            Process p = new ProcessBuilder("/usr/libexec/java_home", "-v", "1.8", "-a", "arm64").redirectErrorStream(true).start();
            String h = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8"))).readLine();
            if (p.waitFor() == 0 && h != null && !h.contains("Internet Plug-Ins")) found.add(new File(h.trim(), "bin/java").getAbsolutePath());
        } catch (Exception ignored) {}
        for (String java : found) {
            try {
                if (!"arm64".equals(machOArch(new File(java)))) continue;
                if (inspect(java).isJava8()) return java;
            } catch (Exception ignored) {}
        }
        return null;
    }

    /** Reads the CPU types of a Mach-O (thin or universal) file. Returns e.g. "arm64", "x86_64", "arm64+x86_64". */
    static String machOArch(File f) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)));
        try {
            int magic = in.readInt();
            if (magic == 0xCAFEBABE || magic == 0xCAFEBABF) { // universal (big-endian header)
                int n = in.readInt();
                StringBuilder sb = new StringBuilder();
                for (int k = 0; k < n && k < 8; k++) {
                    int cpu = in.readInt();
                    in.skipBytes(magic == 0xCAFEBABF ? 28 : 16);
                    if (sb.length() > 0) sb.append('+');
                    sb.append(cpuName(cpu));
                }
                return sb.toString();
            }
            if (magic == 0xCFFAEDFE || magic == 0xCEFAEDFE) { // thin, little-endian
                int cpu = Integer.reverseBytes(in.readInt());
                return cpuName(cpu);
            }
            return "unknown";
        } finally { in.close(); }
    }

    private static String cpuName(int cpu) {
        switch (cpu) {
            case 0x0100000C: return "arm64";
            case 0x01000007: return "x86_64";
            case 7: return "i386";
            case 0x12: return "ppc";
            default: return "cpu" + Integer.toHexString(cpu);
        }
    }

    // ------------------------------------------------------------------ Mojang rules

    /**
     * Mojang library / argument rules: allowed if the last matching rule says "allow". Evaluated for this computer:
     * OS name, OS version (a regex, e.g. "^10\\." for Windows 10 and 11) and arch ("x86" means a 32-bit Java).
     * Feature rules (demo, custom resolution, quick play) only match when Sun Client sets that feature, which it never does.
     */
    static boolean rulesAllow(List<Object> rules, boolean arm64, boolean bits32) {
        if (rules == null || rules.isEmpty()) return true;
        boolean allowed = false;
        String osName = mojangOs();
        for (Object o : rules) {
            Map<String, Object> rule = Json.obj(o);
            if (rule == null) continue;
            boolean matches = true;
            Map<String, Object> os = Json.obj(rule.get("os"));
            if (os != null) {
                if (os.get("name") != null && !osName.equals(os.get("name"))) matches = false;
                if (os.get("version") != null) {
                    try {
                        if (!java.util.regex.Pattern.compile(Json.str(os.get("version"))).matcher(System.getProperty("os.version", "")).find()) matches = false;
                    } catch (Exception e) { matches = false; }
                }
                if (os.get("arch") != null) {
                    String want = Json.str(os.get("arch"));
                    boolean is = want.equals("x86") ? bits32 : want.equals("arm64") || want.equals("aarch64") ? arm64 : !arm64 && !bits32;
                    if (!is) matches = false;
                }
            }
            if (rule.get("features") != null) matches = false;
            if (matches) allowed = "allow".equals(rule.get("action"));
        }
        return allowed;
    }

    // ------------------------------------------------------------------ folders, files, links

    /** The user's Downloads folder (Windows: wherever it was moved to). */
    static File downloadsDir() {
        if (isWindows()) {
            String known = regQuery("HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\Shell Folders",
                    "{374DE290-123F-4565-9164-39C4925E467B}");
            if (known != null && new File(known).isDirectory()) return new File(known);
        }
        return new File(System.getProperty("user.home"), "Downloads");
    }

    /** Moves a file or folder to the Trash (macOS) or the Recycle Bin (Windows) so the user can still restore it. */
    static void moveToTrash(File f) throws IOException {
        if (!f.exists()) return;
        if (isMac()) {
            File trash = new File(System.getProperty("user.home"), ".Trash");
            if (trash.isDirectory()) {
                String name = f.getName();
                File target = new File(trash, name);
                for (int n = 2; target.exists(); n++) target = new File(trash, name + " " + n);
                if (f.renameTo(target)) return;
            }
        } else {
            // Java 9+: Desktop.moveToTrash (Recycle Bin on Windows, the desktop's trash on Linux); reflection keeps Java 8 builds working
            try {
                if (java.awt.Desktop.isDesktopSupported()) {
                    Object d = java.awt.Desktop.getDesktop();
                    Object action = Enum.valueOf((Class) Class.forName("java.awt.Desktop$Action"), "MOVE_TO_TRASH");
                    if ((Boolean) d.getClass().getMethod("isSupported", action.getClass()).invoke(d, action)
                            && (Boolean) d.getClass().getMethod("moveToTrash", File.class).invoke(d, f) && !f.exists()) return;
                }
            } catch (Throwable ignored) {}
        }
        throw new IOException("Could not move " + f.getName() + " to the " + trashName());
    }

    /** Opens a folder or file in Finder / Explorer / the file manager. */
    static void open(File f) throws IOException {
        try {
            java.awt.Desktop.getDesktop().open(f);
            return;
        } catch (Exception e) {
            // Desktop isn't available on every Linux desktop and can fail on network paths: fall back to the shell
        }
        String[] cmd = isMac() ? new String[]{"/usr/bin/open", f.getAbsolutePath()}
                : isWindows() ? new String[]{"explorer.exe", f.getAbsolutePath()}
                : new String[]{"xdg-open", f.getAbsolutePath()};
        new ProcessBuilder(cmd).start();
    }

    /** Opens a web page in the default browser. */
    static void browse(String url) throws IOException {
        try {
            java.awt.Desktop.getDesktop().browse(new java.net.URI(url));
            return;
        } catch (Exception e) {
            // no Desktop support: the shell's own way
        }
        String[] cmd = isMac() ? new String[]{"/usr/bin/open", url}
                : isWindows() ? new String[]{"rundll32.exe", "url.dll,FileProtocolHandler", url}
                : new String[]{"xdg-open", url};
        new ProcessBuilder(cmd).start();
    }

    /** Reads one registry value with reg.exe (Windows only; null if missing). Strings come back as text, DWORDs as "0x1". */
    private static final String GPU_PREFS = "HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences";
    private static final String GPU_HIGH = "GpuPreference=2;";

    /**
     * Windows laptops with two GPUs run javaw.exe on the integrated one unless told otherwise. This writes the same
     * per-program choice as Windows Settings → Display → Graphics → "High performance" for the game's Java, unless
     * the user already picked something there. on = false removes it again (only if it is still ours).
     */
    static void preferDedicatedGpu(String exe, boolean on) {
        if (!isWindows() || exe == null) return;
        String path = new File(exe).getAbsolutePath();
        try {
            String cur = regQuery(GPU_PREFS, path);
            if (on && cur == null) {
                new ProcessBuilder("reg", "add", GPU_PREFS, "/v", path, "/t", "REG_SZ", "/d", GPU_HIGH, "/f")
                        .redirectErrorStream(true).start().waitFor();
            } else if (!on && GPU_HIGH.equals(cur)) {
                new ProcessBuilder("reg", "delete", GPU_PREFS, "/v", path, "/f")
                        .redirectErrorStream(true).start().waitFor();
            }
        } catch (Exception ignored) {}
    }

    /** The GPU choice Windows has for this program ("GpuPreference=2;" = high performance), or null. */
    static String gpuPreference(String exe) {
        return exe == null ? null : regQuery(GPU_PREFS, new File(exe).getAbsolutePath());
    }

    static String regQuery(String key, String value) {
        if (!isWindows()) return null;
        try {
            Process p = new ProcessBuilder("reg", "query", key, "/v", value).redirectErrorStream(true).start();
            String out = Modrinth.readAll(p.getInputStream());
            if (p.waitFor() != 0) return null;
            for (String line : out.split("\r?\n")) {
                String t = line.trim();
                if (!t.startsWith(value)) continue;
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("^" + java.util.regex.Pattern.quote(value) + "\\s+(REG_\\w+)\\s+(.*)$").matcher(t);
                if (m.find()) return m.group(2).trim();
            }
        } catch (Exception ignored) {}
        return null;
    }

    /** Windows "apps use light theme" (null when unknown). */
    static Boolean windowsLightTheme() {
        String v = regQuery("HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize", "AppsUseLightTheme");
        if (v == null) return null;
        return !v.equalsIgnoreCase("0x0");
    }
}
