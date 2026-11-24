package com.vortexclient.launcher;

import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.nio.charset.Charset;

final class Platform {
    private Platform() {}

    static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac");
    }

    /** Info about the Java that will run the game (not necessarily the one running the launcher). */
    static final class JavaInfo {
        final String path, version, arch;
        JavaInfo(String path, String version, String arch) { this.path = path; this.version = version; this.arch = arch; }
        boolean isJava8() { return version.startsWith("1.8"); }
        boolean isArm64() { return arch.equals("aarch64") || arch.equals("arm64"); }
        @Override public String toString() { return "Java " + version + " (" + arch + ") at " + path; }
    }

    /** Runs {@code java -XshowSettings:properties -version} and reads java.version and os.arch. */
    static JavaInfo inspect(String javaPath) throws IOException {
        Process p = new ProcessBuilder(javaPath, "-XshowSettings:properties", "-version").redirectErrorStream(true).start();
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

    /** Looks for an installed Java 8 on macOS, preferring native arm64. Returns null if none found. */
    /**
     * Finds a Java 8 for the game. Minecraft 1.8.9's official LWJGL natives are Intel-only, so an x86_64 Java
     * (runs under Rosetta) is preferred; an arm64 one is only returned when nothing else exists.
     */
    static String findJava8() {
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

    /** Moves a file or folder into ~/.Trash (macOS) so the user can still restore it. */
    static void moveToTrash(File f) throws IOException {
        if (!f.exists()) return;
        File trash = new File(System.getProperty("user.home"), ".Trash");
        if (isMac() && trash.isDirectory()) {
            String name = f.getName();
            File target = new File(trash, name);
            for (int n = 2; target.exists(); n++) target = new File(trash, name + " " + n);
            if (f.renameTo(target)) return;
        }
        throw new IOException("Could not move " + f.getName() + " to the Trash");
    }
}
