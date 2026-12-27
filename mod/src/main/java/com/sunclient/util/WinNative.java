package com.sunclient.util;

import com.sunclient.SunClient;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Sun's small Windows helper (src/native/sunwin.c, x64): DPI awareness for the High resolution option and
 * Afterglow's H.264 recording through Media Foundation. Same recording calls as {@link MacNative}.
 */
public final class WinNative {
    private static Boolean loaded;

    private WinNative() {}

    public static synchronized boolean ok() {
        if (loaded == null) loaded = load();
        return loaded;
    }

    private static boolean load() {
        if (!OS.isWindows() || !System.getProperty("os.arch", "").contains("64")) return false;
        InputStream in = WinNative.class.getResourceAsStream("/natives/sunwin.dll");
        if (in == null) return false;
        try {
            File f = File.createTempFile("sunwin", ".dll");
            f.deleteOnExit();
            OutputStream out = new FileOutputStream(f);
            try {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } finally {
                out.close();
                in.close();
            }
            System.load(f.getAbsolutePath());
            ping();
            return true;
        } catch (Throwable t) {
            SunClient.LOG.warn("Sun Windows helper unavailable: {}", t.toString());
            return false;
        }
    }

    static native boolean ping();
    /** Makes this process DPI aware (call before the window exists): 2 = per monitor v2, 1 = older modes, 0 = failed. */
    static native int dpiAware();
    /** The main display's scale in percent (100, 125, 150...). */
    public static native int displayScale();

    /** The game window over its whole monitor without a frame (true), or back to the window it was. */
    static native boolean borderless(boolean on);
    /** While borderless: covers the monitor again if its size changed. */
    static native boolean borderlessKeep();

    static native long recOpen(String path, boolean segmented, int w, int h, int outW, int outH, int fps, int kbps, int keepSeconds);
    static native boolean recFrame(long handle, java.nio.ByteBuffer pixels, int stride, long timeNs);
    static native boolean recSaveLast(long handle, String out, int seconds);
    static native void recClose(long handle);

    /** What the computer plays without this game, for {@link MusicEar}. */
    static native int earOpen();
    static native int earRate();
    static native int earRead(float[] into);
    static native void earClose();
}
