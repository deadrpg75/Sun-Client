package com.sunclient.util;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** The Windows helper shared with the 1.8.9 client (same JNI names): only Afterglow's encoder is used here. */
public final class WinNative {
    private WinNative() {}
    private static Boolean loaded;

    public static synchronized boolean ok() {
        if (loaded == null) loaded = load();
        return loaded;
    }

    private static boolean load() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (!os.contains("win")) return false;
        try (InputStream in = WinNative.class.getResourceAsStream("/natives/sunwin.dll")) {
            if (in == null) return false;
            File f = File.createTempFile("sunnative", ".dll");
            f.deleteOnExit();
            Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
            System.load(f.getAbsolutePath());
            return true;
        } catch (Throwable t) {
            com.sunclient.SunClient.LOG.warn("Sun native helper unavailable: {}", t.toString());
            return false;
        }
    }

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
