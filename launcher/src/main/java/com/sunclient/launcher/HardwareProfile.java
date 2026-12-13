package com.sunclient.launcher;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Hardware detection and the defaults it picks for 1.8.9 instances: OS, CPU, threads, RAM, GPU and Java. The GPU
 * comes from hardware.properties, which the game writes after every start with the real GL_VENDOR / GL_RENDERER
 * (util/Hardware in the mod); before the first start the launcher asks the OS (macOS: the chip name; Windows:
 * the display adapters through PowerShell / CIM; Linux: lspci). Read-only: nothing here changes system settings,
 * the registry, power plans or drivers.
 *
 * Profiles: mac-apple-silicon, mac-intel, nvidia, amd, intel-arc, integrated (Intel UHD/Iris, AMD APUs), unknown.
 * Each one picks the video options new 1.8.9 instances start with, the heap size and the Java 8 GC flags.
 * The Apple Silicon numbers are measured (docs/PERF.md); the Windows/Linux GPU rows follow what is known about those
 * drivers and were not measured on that hardware.
 */
final class HardwareProfile {
    final String id, label, os, cpu, gpu;
    final int threads;
    final long ramMb;
    /** Where the GPU name came from: "game" (GL_RENDERER from the last start), "system" or "" (unknown). */
    final String gpuSource;

    private HardwareProfile(String id, String os, String cpu, int threads, long ramMb, String gpu, String gpuSource) {
        this.id = id;
        this.os = os;
        this.cpu = cpu;
        this.threads = threads;
        this.ramMb = ramMb;
        this.gpu = gpu;
        this.gpuSource = gpuSource;
        this.label = label(id);
    }

    static String label(String id) {
        if ("mac-apple-silicon".equals(id)) return "Mac with Apple silicon";
        if ("mac-intel".equals(id)) return "Intel Mac";
        if ("nvidia".equals(id)) return "NVIDIA graphics";
        if ("amd".equals(id)) return "AMD Radeon graphics";
        if ("intel-arc".equals(id)) return "Intel Arc graphics";
        if ("integrated".equals(id)) return "Integrated graphics";
        return "Unknown hardware";
    }

    private static HardwareProfile cached;

    static synchronized HardwareProfile get(Paths paths) {
        if (cached == null) cached = detect(paths == null ? null : new File(paths.base, "hardware.properties"));
        return cached;
    }

    static HardwareProfile detect(File gameReport) {
        String os = System.getProperty("os.name", "") + " " + System.getProperty("os.version", "");
        int threads = Runtime.getRuntime().availableProcessors();
        long ram = ramMb();
        String cpu = cpuName();
        String gpu = "", source = "";
        String vendor = "";
        if (gameReport != null && gameReport.isFile()) {
            Properties p = new Properties();
            try {
                InputStreamReader r = new InputStreamReader(new FileInputStream(gameReport), Charset.forName("UTF-8"));
                try { p.load(r); } finally { r.close(); }
                gpu = p.getProperty("glRenderer", "");
                vendor = p.getProperty("glVendor", "");
                if (!gpu.isEmpty()) source = "game";
            } catch (Exception ignored) {}
        }
        if (gpu.isEmpty()) {
            List<String> adapters = systemGpus();
            gpu = pickGpu(adapters);
            if (!gpu.isEmpty()) source = "system";
        }
        String id = classify(System.getProperty("os.name", ""), cpu, vendor + " " + gpu);
        return new HardwareProfile(id, os.trim(), cpu, threads, ram, gpu, source);
    }

    /** Same rules as the mod's util/Hardware.profile. */
    static String classify(String osName, String cpu, String gpu) {
        String os = osName.toLowerCase(Locale.ROOT), v = gpu.toLowerCase(Locale.ROOT);
        if (os.contains("mac")) return Platform.isAppleSilicon() || (cpu != null && cpu.toLowerCase(Locale.ROOT).contains("apple")) ? "mac-apple-silicon" : "mac-intel";
        if (v.contains("nvidia") || v.contains("geforce") || v.contains("quadro") || v.contains("rtx")) return "nvidia";
        if (v.contains("amd") || v.contains("ati ") || v.contains("radeon")) {
            boolean apu = v.contains("radeon(tm) graphics") || v.contains("radeon graphics") || v.contains("vega 3")
                    || v.contains("vega 6") || v.contains("vega 8") || v.contains("vega 10") || v.contains("vega 11")
                    || v.matches(".*radeon\\(tm\\) [0-9]{3}m.*") || v.matches(".*radeon [0-9]{3}m.*");
            return apu ? "integrated" : "amd";
        }
        if (v.contains("intel")) // discrete Arc cards are A/B-series (A770, B580); Meteor Lake's iGPU is just "Intel(R) Arc(TM) Graphics"
            return v.matches(".*arc(\\(tm\\))? [ab][0-9]{3}.*") ? "intel-arc" : "integrated";
        return "unknown";
    }

    /** With several adapters (laptops), the dedicated one: the game is sent to it (Settings → dedicated GPU). */
    static String pickGpu(List<String> adapters) {
        String best = "";
        int bestRank = -1;
        for (String a : adapters) {
            String id = classify("windows", "", a);
            int rank = "nvidia".equals(id) ? 4 : "amd".equals(id) ? 3 : "intel-arc".equals(id) ? 2 : "integrated".equals(id) ? 1 : 0;
            if (rank > bestRank) { bestRank = rank; best = a; }
        }
        return best;
    }

    private static List<String> systemGpus() {
        List<String> out = new ArrayList<String>();
        try {
            if (Platform.isMac()) {
                String chip = run(3000, "/usr/sbin/sysctl", "-n", "machdep.cpu.brand_string");
                if (chip != null && !chip.isEmpty()) out.add(chip.trim() + " GPU");
            } else if (Platform.isWindows()) {
                String s = run(8000, "powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                        "Get-CimInstance Win32_VideoController | ForEach-Object { $_.Name }");
                if (s != null) for (String l : s.split("\r?\n")) if (!l.trim().isEmpty()) out.add(l.trim());
            } else {
                String s = run(3000, "lspci");
                if (s != null) for (String l : s.split("\n")) if (l.contains("VGA") || l.contains("3D controller")) out.add(l.substring(l.indexOf(':', 8) + 1).trim());
            }
        } catch (Exception ignored) {}
        return out;
    }

    static String cpuName() {
        try {
            if (Platform.isMac()) return orUnknown(run(3000, "/usr/sbin/sysctl", "-n", "machdep.cpu.brand_string"));
            if (Platform.isWindows()) {
                String v = Platform.regQuery("HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", "ProcessorNameString");
                return orUnknown(v != null ? v : System.getenv("PROCESSOR_IDENTIFIER"));
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream("/proc/cpuinfo"), Charset.forName("UTF-8")));
            try {
                for (String l; (l = r.readLine()) != null; ) if (l.startsWith("model name")) return l.substring(l.indexOf(':') + 1).trim();
            } finally { r.close(); }
        } catch (Exception ignored) {}
        return "unknown";
    }

    private static String orUnknown(String s) { return s == null || s.trim().isEmpty() ? "unknown" : s.trim(); }

    static long ramMb() {
        try {
            Object os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            Class<?> c = Class.forName("com.sun.management.OperatingSystemMXBean");
            return ((Long) c.getMethod("getTotalPhysicalMemorySize").invoke(os)) / 1048576;
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String run(long timeoutMs, String... cmd) throws Exception {
        final Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        final StringBuilder sb = new StringBuilder();
        Thread reader = new Thread(new Runnable() {
            public void run() {
                try {
                    BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8")));
                    for (String l; (l = r.readLine()) != null; ) synchronized (sb) { sb.append(l).append('\n'); }
                } catch (Exception ignored) {}
            }
        });
        reader.setDaemon(true);
        reader.start();
        reader.join(timeoutMs);
        if (reader.isAlive()) { p.destroy(); return null; }
        p.waitFor();
        synchronized (sb) { return sb.toString().trim(); }
    }

    // ---- what each profile picks -------------------------------------------------------------------------------

    boolean apple() { return id.startsWith("mac-"); }
    boolean weakGpu() { return "integrated".equals(id) || "mac-intel".equals(id); }

    /** options.txt for a new 1.8.9 instance (on top of the Max FPS template). */
    Map<String, String> videoOptions() {
        Map<String, String> m = new HashMap<String, String>();
        m.put("useVbo", "true");                              // VBOs off cost ~65% on Apple GL; on by default elsewhere too
        m.put("fboEnable", "false");                          // measured on Apple GL; saves a full-screen blit everywhere
        m.put("renderDistance", weakGpu() ? "6" : "8");
        m.put("enableVsync", "false");
        return m;
    }

    /** optionsof.txt for Forge + OptiFine instances. */
    Map<String, String> optifineOptions() {
        Map<String, String> m = new HashMap<String, String>();
        // Render Regions cost ~65-70% on Apple's OpenGL; NVIDIA / AMD / Intel drivers draw terrain faster with them
        m.put("ofRenderRegions", apple() ? "false" : "true");
        m.put("ofFastRender", "true");
        m.put("ofSmoothFps", "false");
        return m;
    }

    /** Heap for 1.8.9 (MB): enough for 512x packs without making G1 scan a huge heap. */
    int legacyHeapMb() {
        long ram = ramMb;
        if (ram > 0 && ram <= 4096) return 1536;
        if (ram > 0 && ram <= 8192) return 2048;
        return 3072;
    }

    /** GC for 1.8.9, see legacyGcFlags. -Dsun.gc=g1|parallel|cms overrides it (benchmarks). */
    String legacyGc() {
        String forced = System.getProperty("sun.gc");
        if (forced != null && !forced.isEmpty()) return forced;
        return "g1";
    }

    /** Java 8 GC flags for 1.8.9 (see docs/PERF.md for the measurements behind the choice). */
    List<String> legacyGcFlags() {
        List<String> f = new ArrayList<String>();
        String gc = legacyGc();
        if ("parallel".equals(gc)) {
            f.add("-XX:+UseParallelGC");
            f.add("-XX:+UseParallelOldGC");
        } else if ("cms".equals(gc)) {
            f.add("-XX:+UseConcMarkSweepGC");
            f.add("-XX:+CMSParallelRemarkEnabled");
            f.add("-XX:+UseParNewGC");
            f.add("-XX:CMSInitiatingOccupancyFraction=70");
            f.add("-XX:+UseCMSInitiatingOccupancyOnly");
        } else {
            f.add("-XX:+UseG1GC");
            f.add("-XX:+ParallelRefProcEnabled");
            f.add("-XX:MaxGCPauseMillis=50");
            f.add("-XX:+UnlockExperimentalVMOptions");
            f.add("-XX:G1NewSizePercent=20");
            f.add("-XX:G1ReservePercent=20");
            f.add("-XX:G1HeapRegionSize=16M");
        }
        f.add("-XX:+DisableExplicitGC");
        return f;
    }

    String summary() {
        return label + " | " + os + " | " + cpu + ", " + threads + " threads | " + (ramMb / 1024) + " GB RAM | "
                + (gpu.isEmpty() ? "GPU unknown" : gpu + ("game".equals(gpuSource) ? " (OpenGL)" : ""))
                + " | Java " + System.getProperty("java.version");
    }
}
