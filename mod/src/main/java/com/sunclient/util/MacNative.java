package com.sunclient.util;

import com.sunclient.SunClient;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Sun's own small macOS helper (src/native/sunmac.m, universal arm64 + x86_64): fullscreen toggle,
 * window state and App Nap. Used instead of JNA because Minecraft 1.8.9's JNA (3.4.0) has no Apple Silicon
 * build, so it can't work when the game runs natively.
 */
public final class MacNative {
    private static Boolean loaded;

    private MacNative() {}

    public static synchronized boolean ok() {
        if (loaded == null) loaded = load();
        return loaded;
    }

    private static boolean load() {
        if (!System.getProperty("os.name", "").toLowerCase().contains("mac")) return false;
        InputStream in = MacNative.class.getResourceAsStream("/natives/libsunmac.dylib");
        if (in == null) return false;
        try {
            File f = File.createTempFile("sunmac", ".dylib");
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
            hasWindow();      // make sure the functions link
            return true;
        } catch (Throwable t) {
            SunClient.LOG.warn("Sun macOS helper unavailable: {}", t.toString());
            return false;
        }
    }

    static native boolean hasWindow();
    static native boolean isFullscreen();
    static native void toggleFullscreen();
    static native boolean beginActivity();
    private static native String refreshContext(boolean best);
    private static native long backingSize();

    private static native void flushUpdate();
    private static boolean flushOk = true;

    /**
     * Applies AppKit's own context update, if one came in since the last frame (see sunmac.m: done between
     * frames, so the main thread never resizes the surface while the game draws on it).
     */
    public static void flushContextUpdate() {
        if (!flushOk || !ok()) return;
        try { flushUpdate(); } catch (UnsatisfiedLinkError e) { flushOk = false; }
    }

    /** Sets the GL view to a Retina (2x) or plain (1x) drawable and refreshes it (see sunmac.m). */
    public static boolean refreshDrawable(boolean retina) {
        if (!ok()) return false;
        try {
            SunClient.LOG.info("Refreshed GL drawable: {}", refreshContext(retina));
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    private static native void reattach(boolean best);

    /** Gives the GL view a new surface, 2x or 1x. */
    public static void newSurface(boolean retina) {
        if (!ok()) return;
        try { reattach(retina); } catch (UnsatisfiedLinkError ignored) {}
    }

    private static native long viewSize();

    /** The game view's size in points as (w << 32 | h), 0 if unknown. LWJGL's own size stands still while frames are paused. */
    public static long points() {
        if (!ok()) return 0;
        try { return viewSize(); } catch (UnsatisfiedLinkError e) { return 0; }
    }

    /** The drawable's size in pixels as AppKit has it {w, h}, or null if unknown. */
    public static int[] drawableSize() {
        if (!ok()) return null;
        try {
            long v = backingSize();
            int w = (int) (v >>> 32), h = (int) v;
            return w > 0 && h > 0 ? new int[]{w, h} : null;
        } catch (UnsatisfiedLinkError e) {
            return null;
        }
    }

    // Afterglow (recording), see sunmac.m
    static native long recOpen(String path, boolean segmented, int w, int h, int outW, int outH, int fps, int kbps, int keepSeconds);
    static native boolean recFrame(long handle, java.nio.ByteBuffer pixels, int stride, long timeNs);
    static native boolean recSaveLast(long handle, String out, int seconds);
    static native void recClose(long handle);

    /** The sound of one music app, for {@link MusicEar} (macOS 14.2+). */
    static native int earOpen(String bundle);
    static native int earRate();
    static native int earRead(float[] into);
    static native void earClose();
}
