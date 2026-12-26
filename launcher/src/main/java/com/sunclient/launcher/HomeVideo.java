package com.sunclient.launcher;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Plays the Home background video (/art/home-loop.mp4, the 24 s clifftop loop) with the system's own video decoder
 * through a small native helper, so the launcher needs no libraries: AVFoundation on macOS
 * (launcher/src/native/sunvideo.m → natives/libsunvideo.dylib) and Media Foundation on Windows
 * (launcher/src/native/sunvideo_win.c → natives/sunvideo.dll). Frames are decoded on their own thread into one of
 * two images and paced by their timestamps; the video loops forever. Only while {@link #active} is on: Home hidden or
 * the window in the background means no decoding at all.
 *
 * If the helper or the decoder isn't there ({@link #load} returns null), Home shows the still frame instead.
 */
final class HomeVideo {
    private static Boolean ok;

    static synchronized boolean available() {
        if (ok != null) return ok;
        ok = false;
        try {
            if (Boolean.getBoolean("sun.video.off")) return false;
            String lib = Platform.isWindows() ? "sunvideo.dll" : Platform.isMac() ? "libsunvideo.dylib" : null;
            if (lib == null) return false;
            File f = extract("/natives/" + lib, File.createTempFile("sunvideo", lib.substring(lib.lastIndexOf('.'))));
            if (f == null) return false;
            f.deleteOnExit();
            System.load(f.getAbsolutePath());
            ok = true;
        } catch (Throwable t) { ok = false; }
        return ok;
    }

    private static native long open(String path);
    private static native int size(long h);
    private static native long next(long h, int[] dst);
    private static native void close(long h);

    private static File extract(String res, File to) throws Exception {
        try (InputStream in = HomeVideo.class.getResourceAsStream(res)) {
            if (in == null) return null;
            try (OutputStream out = new FileOutputStream(to)) {
                byte[] b = new byte[1 << 16]; int n;
                while ((n = in.read(b)) > 0) out.write(b, 0, n);
            }
        }
        return to;
    }

    // ------------------------------------------------------------------ player

    final int width, height;
    private final long handle;
    private final BufferedImage[] images = new BufferedImage[2];
    private final int[][] pixels = new int[2][];
    private volatile int shown = -1;            // which image holds the newest frame (-1 = none yet)
    private volatile boolean active, running = true;
    private final Runnable changed;
    /** Where the video is, in ms (design checks). */
    static volatile long at;

    private HomeVideo(long handle, Runnable changed) {
        this.handle = handle;
        this.changed = changed;
        int s = size(handle);
        width = s >>> 16;
        height = s & 0xFFFF;
        for (int i = 0; i < 2; i++) {
            images[i] = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            pixels[i] = ((DataBufferInt) images[i].getRaster().getDataBuffer()).getData();   // untracked: uploaded every draw
        }
        Thread t = new Thread(this::run, "Home video");
        t.setDaemon(true);
        t.start();
    }

    /**
     * The bundled video, copied once into {@code cacheDir} (AVFoundation reads files, not jar entries). Null when it
     * can't play here. {@code changed} runs on the decoding thread whenever a new frame is ready.
     */
    static HomeVideo load(File cacheDir, Runnable changed) {
        if (!available()) return null;
        try {
            File mp4 = new File(cacheDir, "home-loop.mp4");
            long want = resourceSize("/art/home-loop.mp4");
            if (want <= 0) return null;
            if (!mp4.isFile() || mp4.length() != want) {
                cacheDir.mkdirs();
                File tmp = new File(cacheDir, "home-loop.mp4.part");
                if (extract("/art/home-loop.mp4", tmp) == null) return null;
                if (!tmp.renameTo(mp4)) { mp4.delete(); if (!tmp.renameTo(mp4)) return null; }
            }
            long h = open(mp4.getAbsolutePath());
            if (h == 0) return null;
            int sz = size(h);
            if ((sz >>> 16) == 0 || (sz & 0xFFFF) == 0) { close(h); return null; }
            return new HomeVideo(h, changed);
        } catch (Throwable t) {
            return null;
        }
    }

    private static long resourceSize(String res) {
        try {
            java.net.URLConnection c = HomeVideo.class.getResource(res).openConnection();
            return c.getContentLengthLong();
        } catch (Exception e) { return -1; }
    }

    /** The newest frame, or null before the first one. */
    BufferedImage frame() { int i = shown; return i < 0 ? null : images[i]; }

    void active(boolean on) { if (on != active) { active = on; if (on) synchronized (this) { notifyAll(); } } }

    void dispose() { running = false; synchronized (this) { notifyAll(); } }

    private void run() {
        long start = 0, lastPts = -1, frameMs = 33;
        boolean wasActive = false;
        try {
            while (running) {
                if (!active) { wasActive = false; synchronized (this) { try { wait(500); } catch (InterruptedException ignored) {} } continue; }
                int back = shown == 0 ? 1 : 0;
                long pts = next(handle, pixels[back]);
                if (pts < 0) break;
                long now = System.nanoTime() / 1_000_000;
                if (!wasActive || lastPts < 0) start = now - pts;               // (re)starting: play from here
                else if (pts < lastPts) start += lastPts + frameMs;              // looped: carry on seamlessly
                else if (pts > lastPts) frameMs = pts - lastPts;
                lastPts = pts;
                at = pts;
                wasActive = true;
                long wait = start + pts - now;
                if (wait > 0) Thread.sleep(wait);
                else if (wait < -250) start = now - pts;                       // fell behind (e.g. a busy moment): catch up
                shown = back;
                changed.run();
            }
        } catch (InterruptedException ignored) {
        } finally {
            close(handle);
        }
    }
}
