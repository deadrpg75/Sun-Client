package com.vortexclient.util;

import java.io.File;
import java.util.Locale;

/** Which OS the game runs on, and the few things that differ (opening folders, system dark mode). */
public final class OS {
    private static final String NAME = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);

    private OS() {}

    public static boolean isMac() { return NAME.contains("mac"); }

    public static boolean isWindows() { return NAME.startsWith("windows"); }

    /** Opens a folder in Finder / Explorer / the file manager. */
    public static void openFolder(File dir) {
        dir.mkdirs();
        try {
            String[] cmd = isMac() ? new String[]{"open", dir.getAbsolutePath()}
                    : isWindows() ? new String[]{"explorer.exe", dir.getAbsolutePath()}
                    : new String[]{"xdg-open", dir.getAbsolutePath()};
            new ProcessBuilder(cmd).start();
        } catch (Exception e) {
            org.lwjgl.Sys.openURL(dir.toURI().toString());
        }
    }

    /** True when the system is in dark mode (macOS Dark appearance, Windows "app mode" Dark). */
    public static boolean systemDark() {
        try {
            if (isMac()) {
                Process p = new ProcessBuilder("/usr/bin/defaults", "read", "-g", "AppleInterfaceStyle").redirectErrorStream(true).start();
                String out = read(p);
                return out.trim().equalsIgnoreCase("Dark");
            }
            if (isWindows()) {
                Process p = new ProcessBuilder("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
                        "/v", "AppsUseLightTheme").redirectErrorStream(true).start();
                String out = read(p);
                return out.contains("AppsUseLightTheme") && out.trim().endsWith("0x0");
            }
        } catch (Exception ignored) {}
        return false;
    }

    /**
     * Windows: a native "open file" dialog for PNGs (the game runs headless AWT, so no FileDialog). Null if cancelled.
     */
    public static File pickPngWindows(String title) {
        String ps = "Add-Type -AssemblyName System.Windows.Forms;"
                + "$d=New-Object System.Windows.Forms.OpenFileDialog;$d.Title=$env:SUN_TITLE;$d.Filter='PNG images (*.png)|*.png';"
                + "$f=New-Object System.Windows.Forms.Form;$f.TopMost=$true;"
                + "if($d.ShowDialog($f) -eq 'OK'){[Console]::Out.Write($d.FileName)}";
        try {
            ProcessBuilder pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-STA", "-Command", ps);
            pb.environment().put("SUN_TITLE", title);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String out = read(p).trim();
            File f = out.isEmpty() ? null : new File(out);
            return f != null && f.isFile() ? f : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String read(Process p) throws Exception {
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        java.io.InputStream in = p.getInputStream();
        byte[] b = new byte[4096];
        for (int n; (n = in.read(b)) > 0; ) buf.write(b, 0, n);
        p.waitFor();
        return new String(buf.toByteArray(), "UTF-8");
    }
}
