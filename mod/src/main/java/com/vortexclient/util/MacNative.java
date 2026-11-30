package com.vortexclient.util;

import com.vortexclient.VortexClient;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Vortex's own small macOS helper (src/native/vortexmac.m, universal arm64 + x86_64): fullscreen toggle,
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
        InputStream in = MacNative.class.getResourceAsStream("/natives/libvortexmac.dylib");
        if (in == null) return false;
        try {
            File f = File.createTempFile("vortexmac", ".dylib");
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
            VortexClient.LOG.warn("Vortex macOS helper unavailable: {}", t.toString());
            return false;
        }
    }

    static native boolean hasWindow();
    static native boolean isFullscreen();
    static native void toggleFullscreen();
    static native boolean beginActivity();
    private static native String refreshContext(boolean best);
    private static native long backingSize();

    private static native void lockGl();
    private static native void unlockGl();
    private static boolean lockOk = true;

    /**
     * Holds the GL context's lock while the game draws a frame, so AppKit's own main-thread context update during
     * a fullscreen resize can't run at the same time (two threads in one Metal command buffer aborted the game).
     */
    public static void lockFrame() {
        if (!lockOk || !ok()) return;
        try { lockGl(); } catch (UnsatisfiedLinkError e) { lockOk = false; }
    }

    public static void unlockFrame() {
        if (!lockOk || !ok()) return;
        try { unlockGl(); } catch (UnsatisfiedLinkError e) { lockOk = false; }
    }

    /** Sets the GL view to a Retina (2x) or plain (1x) drawable and refreshes it (see vortexmac.m). */
    public static boolean refreshDrawable(boolean retina) {
        if (!ok()) return false;
        try {
            VortexClient.LOG.info("Refreshed GL drawable: {}", refreshContext(retina));
            return true;
        } catch (UnsatisfiedLinkError e) {
            return false;
        }
    }

    /** The drawable's real size in pixels {w, h}, or null if unknown. */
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

    // Afterglow (recording), see vortexmac.m
    static native long recOpen(String path, boolean segmented, int w, int h, int outW, int outH, int fps, int kbps, int keepSeconds);
    static native boolean recFrame(long handle, java.nio.ByteBuffer pixels, int stride, long timeNs);
    static native boolean recSaveLast(long handle, String out, int seconds);
    static native void recClose(long handle);
}
