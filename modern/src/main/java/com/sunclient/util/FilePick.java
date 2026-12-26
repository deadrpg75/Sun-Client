package com.sunclient.util;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** A native "open file" dialog (Finder on macOS, Explorer on Windows, zenity on Linux). Blocks; call off the render thread. */
public final class FilePick {
    private FilePick() {}

    private static final String OS = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);

    /** Null when cancelled. {@code ext} like "sunpreset" (only used to filter on Windows / Linux). */
    public static File choose(String title, String ext) {
        try {
            ProcessBuilder pb;
            if (OS.contains("mac")) {
                pb = new ProcessBuilder("/usr/bin/osascript", "-e",
                        "POSIX path of (choose file with prompt \"" + title.replace("\"", "'") + "\")");
            } else if (OS.startsWith("windows")) {
                String ps = "Add-Type -AssemblyName System.Windows.Forms;"
                        + "$d=New-Object System.Windows.Forms.OpenFileDialog;$d.Title=$env:SUN_TITLE;"
                        + "$d.Filter=$env:SUN_FILTER;$f=New-Object System.Windows.Forms.Form;$f.TopMost=$true;"
                        + "if($d.ShowDialog($f) -eq 'OK'){[Console]::Out.Write($d.FileName)}";
                pb = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-STA", "-Command", ps);
                pb.environment().put("SUN_TITLE", title);
                pb.environment().put("SUN_FILTER", "Sun Client files (*." + ext + ")|*." + ext + "|All files (*.*)|*.*");
            } else {
                pb = new ProcessBuilder("zenity", "--file-selection", "--title=" + title, "--file-filter=*." + ext);
            }
            pb.redirectErrorStream(false);
            Process p = com.sunclient.net.NoLeftovers.helper(pb.start());
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            InputStream in = p.getInputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) buf.write(b, 0, n);
            p.waitFor();
            String out = new String(buf.toByteArray(), StandardCharsets.UTF_8).trim();
            File f = out.isEmpty() ? null : new File(out);
            return f != null && f.isFile() ? f : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Opens a web link in the default browser. */
    public static void browse(String url) {
        try {
            if (OS.contains("mac")) new ProcessBuilder("open", url).start();
            else if (OS.startsWith("windows")) new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
            else new ProcessBuilder("xdg-open", url).start();
        } catch (Exception ignored) {}
    }

    /** Shows a file in Finder / Explorer. */
    public static void reveal(File f) {
        try {
            if (OS.contains("mac")) new ProcessBuilder("open", "-R", f.getAbsolutePath()).start();
            else if (OS.startsWith("windows")) new ProcessBuilder("explorer.exe", "/select," + f.getAbsolutePath()).start();
            else new ProcessBuilder("xdg-open", f.getParentFile().getAbsolutePath()).start();
        } catch (Exception ignored) {}
    }

    /** The user's Downloads folder (falls back to home). */
    public static File downloads() {
        File d = new File(System.getProperty("user.home"), "Downloads");
        return d.isDirectory() ? d : new File(System.getProperty("user.home"));
    }
}
