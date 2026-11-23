package com.vortexclient.launcher;

import java.io.*;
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
    static String findJava8() {
        if (!isMac()) return null;
        for (String arch : new String[]{"arm64", "x86_64"}) {
            try {
                Process p = new ProcessBuilder("/usr/libexec/java_home", "-v", "1.8", "-a", arch).redirectErrorStream(true).start();
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8")));
                String home = r.readLine();
                if (p.waitFor() == 0 && home != null) {
                    File java = new File(home.trim(), "bin/java");
                    if (java.canExecute()) return java.getAbsolutePath();
                }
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
