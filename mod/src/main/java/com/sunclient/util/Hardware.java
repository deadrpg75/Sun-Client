package com.sunclient.util;

import com.sunclient.SunClient;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.util.Locale;
import java.util.Properties;

/**
 * What the game runs on: OS, CPU model and cores, RAM, Java, the GPU as OpenGL reports it (GL_VENDOR / GL_RENDERER /
 * GL_VERSION) and the display's refresh rate, plus the hardware profile that picks defaults (see profile()).
 * capture() runs once on the render thread after the window exists; the result is written to
 * &lt;launcher data&gt;/hardware.properties so the launcher can use the real GPU name for new instances' defaults.
 * Read-only: nothing here changes system settings.
 */
public final class Hardware {
    private Hardware() {}

    public static volatile String glVendor = "", glRenderer = "", glVersion = "";
    public static volatile int refreshHz;
    private static volatile String cpu;
    private static boolean captured;

    /** Reads the GL strings and refresh rate (render thread, after Display.create), then writes hardware.properties. */
    public static void capture() {
        if (captured) return;
        captured = true;
        try {
            glVendor = str(org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VENDOR));
            glRenderer = str(org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_RENDERER));
            glVersion = str(org.lwjgl.opengl.GL11.glGetString(org.lwjgl.opengl.GL11.GL_VERSION));
        } catch (Throwable ignored) {}
        try {
            refreshHz = org.lwjgl.opengl.Display.getDesktopDisplayMode().getFrequency();
        } catch (Throwable ignored) {}
        Thread t = new Thread(new Runnable() {
            public void run() {
                cpu();                                              // runs sysctl / reg query off the render thread
                SunClient.LOG.info("Hardware: " + summary());
                write();
            }
        }, "Sun hardware");
        t.setDaemon(true);
        t.start();
    }

    private static String str(String s) { return s == null ? "" : s.trim(); }

    /** CPU model name: sysctl on macOS, the processor's name in the registry (read only) on Windows, /proc/cpuinfo on Linux. */
    public static String cpu() {
        if (cpu != null) return cpu;
        String c = null;
        try {
            if (OS.isMac()) {
                c = run("/usr/sbin/sysctl", "-n", "machdep.cpu.brand_string");
            } else if (OS.isWindows()) {
                String out = run("reg", "query", "HKLM\\HARDWARE\\DESCRIPTION\\System\\CentralProcessor\\0", "/v", "ProcessorNameString");
                int i = out == null ? -1 : out.indexOf("REG_SZ");
                if (i >= 0) c = out.substring(i + 6).trim();
            } else {
                BufferedReader r = new BufferedReader(new InputStreamReader(new java.io.FileInputStream("/proc/cpuinfo"), "UTF-8"));
                try {
                    for (String l; (l = r.readLine()) != null; ) {
                        if (l.startsWith("model name")) { c = l.substring(l.indexOf(':') + 1).trim(); break; }
                    }
                } finally { r.close(); }
            }
        } catch (Throwable ignored) {}
        if (c == null || c.trim().isEmpty()) c = System.getenv("PROCESSOR_IDENTIFIER");
        cpu = c == null ? "unknown" : c.trim();
        return cpu;
    }

    private static String run(String... cmd) throws Exception {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
        try {
            for (String l; (l = r.readLine()) != null; ) sb.append(l).append('\n');
        } finally { r.close(); }
        p.waitFor();
        return sb.toString().trim();
    }

    /** Physical memory in MB (HotSpot's OperatingSystemMXBean), or 0. */
    public static long ramMb() {
        try {
            Object os = java.lang.management.ManagementFactory.getOperatingSystemMXBean();
            Class<?> c = Class.forName("com.sun.management.OperatingSystemMXBean");
            return ((Long) c.getMethod("getTotalPhysicalMemorySize").invoke(os)) / 1048576;
        } catch (Throwable t) {
            return 0;
        }
    }

    public static String gcNames() {
        StringBuilder sb = new StringBuilder();
        for (java.lang.management.GarbageCollectorMXBean b : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
            if (sb.length() > 0) sb.append(" + ");
            sb.append(b.getName());
        }
        return sb.toString();
    }

    /**
     * The hardware profile, from the OS, CPU architecture and GL renderer. Same names as the launcher's
     * HardwareProfile: mac-apple-silicon, mac-intel, nvidia, amd, intel-arc, integrated, unknown.
     */
    public static String profile() { return profile(System.getProperty("os.name", ""), System.getProperty("os.arch", ""), cpu(), glVendor, glRenderer); }

    public static String profile(String osName, String arch, String cpuName, String vendor, String renderer) {
        String os = osName.toLowerCase(Locale.ROOT), v = (vendor + " " + renderer).toLowerCase(Locale.ROOT);
        if (os.contains("mac")) {
            boolean apple = v.contains("apple") || (cpuName != null && cpuName.toLowerCase(Locale.ROOT).contains("apple"));
            return apple ? "mac-apple-silicon" : "mac-intel";
        }
        if (v.contains("nvidia") || v.contains("geforce") || v.contains("quadro") || v.contains("rtx")) return "nvidia";
        if (v.contains("amd") || v.contains("ati ") || v.contains("radeon")) {
            // APUs: "AMD Radeon(TM) Graphics", "Radeon Vega 8", "Radeon 780M"; discrete cards say RX / Pro / a model number
            boolean apu = v.contains("radeon(tm) graphics") || v.contains("radeon graphics") || v.contains("vega 3")
                    || v.contains("vega 6") || v.contains("vega 8") || v.contains("vega 10") || v.contains("vega 11")
                    || v.matches(".*radeon\\(tm\\) [0-9]{3}m.*") || v.matches(".*radeon [0-9]{3}m.*");
            return apu ? "integrated" : "amd";
        }
        if (v.contains("intel")) // discrete Arc cards are A/B-series (A770, B580); Meteor Lake's iGPU is just "Intel(R) Arc(TM) Graphics"
            return v.matches(".*arc(\\(tm\\))? [ab][0-9]{3}.*") ? "intel-arc" : "integrated";
        return "unknown";
    }

    /** Built-in graphics (Intel UHD / Iris, AMD APUs, Intel Macs), as in the launcher's HardwareProfile.weakGpu. */
    public static boolean weakGpu() { String p = profile(); return "integrated".equals(p) || "mac-intel".equals(p); }

    /** Render distance for the Max FPS settings on this computer. */
    public static int fastRenderDistance() { return weakGpu() ? 6 : 8; }

    public static String summary() {
        Runtime rt = Runtime.getRuntime();
        return String.format(Locale.ROOT, "%s %s (%s) | CPU %s, %d threads | RAM %d MB | Java %s %s (%s), heap max %d MB, GC %s | GL %s / %s / %s | %d Hz | profile %s | %s",
                System.getProperty("os.name"), System.getProperty("os.version"), System.getProperty("os.arch"),
                cpu(), rt.availableProcessors(), ramMb(), System.getProperty("java.version"), System.getProperty("java.vendor"),
                System.getProperty("sun.arch.data.model", "?") + "-bit", rt.maxMemory() / 1048576, gcNames(),
                glVendor, glRenderer, glVersion, refreshHz, profile(),
                com.sunclient.platform.Platform.get() == null ? "?" : com.sunclient.platform.Platform.get().name());
    }

    /** hardware.properties in the launcher's data folder (-Dsun.data), read by the launcher's HardwareProfile. */
    private static void write() {
        String data = System.getProperty("sun.data");
        if (data == null || glRenderer.isEmpty()) return;
        Properties p = new Properties();
        p.setProperty("os", System.getProperty("os.name", "") + " " + System.getProperty("os.version", ""));
        p.setProperty("arch", System.getProperty("os.arch", ""));
        p.setProperty("cpu", cpu());
        p.setProperty("threads", String.valueOf(Runtime.getRuntime().availableProcessors()));
        p.setProperty("ramMb", String.valueOf(ramMb()));
        p.setProperty("glVendor", glVendor);
        p.setProperty("glRenderer", glRenderer);
        p.setProperty("glVersion", glVersion);
        p.setProperty("refreshHz", String.valueOf(refreshHz));
        p.setProperty("profile", profile());
        p.setProperty("time", String.valueOf(System.currentTimeMillis()));
        try {
            File f = new File(data, "hardware.properties");
            Writer w = new OutputStreamWriter(new FileOutputStream(f), "UTF-8");
            try { p.store(w, "Sun Client: hardware the game saw last (read by the launcher for new instances' defaults)"); } finally { w.close(); }
        } catch (Throwable ignored) {}
    }
}
