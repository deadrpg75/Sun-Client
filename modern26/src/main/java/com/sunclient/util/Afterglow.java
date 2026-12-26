package com.sunclient.util;

import com.sunclient.config.ClientSettings;
import com.sunclient.hooks.RetinaSwitch;
import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Afterglow's encoder side: frames read back from the GPU (bottom-up RGBA, see hooks/AfterglowGrab) are turned into
 * BGRA on a worker thread and handed to the native H.264 encoder (AVFoundation on macOS, Media Foundation on
 * Windows), the same one the 1.8.9 client uses. A manual recording and the shadow rewind share every frame.
 * Opening and closing a file takes the encoder up to half a second, so only the worker thread ever does it.
 */
public final class Afterglow {
    private Afterglow() {}

    private static volatile long record, shadow;
    /** A recording was asked for (the worker opens and closes the file itself). */
    private static volatile boolean recordWanted;
    private static volatile long recordStart;
    private static long lastNs;
    private static volatile String toast = "";
    private static volatile long toastUntil;
    private static volatile boolean saving;
    /** Frames the GPU still has to hand back; above 3 we skip frames instead of piling up. */
    public static final AtomicInteger inFlight = new AtomicInteger();
    /** Frames (Object[]) and jobs (Runnable) for the worker, in order; at most 3 frames wait. */
    private static final LinkedBlockingQueue<Object> queue = new LinkedBlockingQueue<>();
    private static final AtomicInteger waiting = new AtomicInteger();
    private static final ArrayBlockingQueue<ByteBuffer> pool = new ArrayBlockingQueue<>(4);
    private static volatile Thread worker;
    /** null = the native helper is still loading (seconds, the first time macOS checks it). */
    private static volatile Boolean ready;

    static {
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { synchronized (Afterglow.class) { if (record != 0) { close(record); record = 0; } } } catch (Throwable ignored) {}
        }, "Afterglow finish"));
    }

    static boolean nativeOk() { return MacNative.ok() || WinNative.ok(); }
    private static long open(String path, boolean seg, int w, int h, int ow, int oh, int fps, int kbps, int keep) {
        long r = MacNative.ok() ? MacNative.recOpen(path, seg, w, h, ow, oh, fps, kbps, keep) : WinNative.recOpen(path, seg, w, h, ow, oh, fps, kbps, keep);
        if (r != 0) SIZES.put(r, (long) w << 32 | h);
        return r;
    }
    /** Every recording's frame size. A frame of another size (the window just changed) must never reach the encoder: it would read past its end. */
    private static final java.util.Map<Long, Long> SIZES = new java.util.concurrent.ConcurrentHashMap<Long, Long>();
    private static boolean fits(long rec, int w, int h) {
        Long size = SIZES.get(rec);
        return size != null && size == ((long) w << 32 | h);
    }
    private static void write(long h, ByteBuffer px, int w, int rows, long ns) {
        if (!fits(h, w, rows)) return;
        int stride = w * 4;
        if (MacNative.ok()) MacNative.recFrame(h, px, stride, ns); else WinNative.recFrame(h, px, stride, ns);
    }
    private static boolean saveLast(long h, String out, int seconds) {
        return MacNative.ok() ? MacNative.recSaveLast(h, out, seconds) : WinNative.recSaveLast(h, out, seconds);
    }
    private static void close(long h) { SIZES.remove(h); if (MacNative.ok()) MacNative.recClose(h); else WinNative.recClose(h); }

    private static int testTicks = -1;
    private static boolean logged;
    /** -Dsun.afterglow.test=true: records 4 s once a world is loaded (test hook). */
    public static void testTick() {
        if (!Boolean.getBoolean("sun.afterglow.test") || testTicks == -2) return;
        if (testTicks == -1 && !logged) { logged = true; com.sunclient.SunClient.LOG.info("Afterglow test: waiting for a world"); }
        if (Minecraft.getInstance().player == null) return;
        if (testTicks < 0) { Modules.AFTERGLOW.setEnabled(true); toggleRecording(); testTicks = 0; com.sunclient.SunClient.LOG.info("Afterglow test: recording {}", recordWanted); }
        else if (++testTicks == 80) { toggleRecording(); testTicks = -2; com.sunclient.SunClient.LOG.info("Afterglow test: saved"); }
    }

    public static boolean recording() { return recordWanted; }
    public static long recordingSeconds() { return !recordWanted ? 0 : (System.currentTimeMillis() - recordStart) / 1000; }
    public static String toast() { return System.currentTimeMillis() < toastUntil ? toast : null; }
    private static void say(String s) { toast = s; toastUntil = System.currentTimeMillis() + 3000; }
    static File dir() { File d = new File(Minecraft.getInstance().gameDirectory, "recordings"); d.mkdirs(); return d; }
    private static String stamp() { return new SimpleDateFormat("yyyy-MM-dd HH-mm-ss").format(new Date()); }

    private static int[] outSize(int w, int h) {
        var m = Modules.AFTERGLOW;
        int maxH = m.resolution.is("720p") ? 720 : m.resolution.is("1080p") ? 1080 : 100000;
        if (h <= maxH) return new int[]{w & ~1, h & ~1};
        return new int[]{Math.round(w * (maxH / (float) h)) & ~1, maxH & ~1};
    }

    // ------------------------------------------------------------------ controls (render thread)

    public static void toggleRecording() {
        var m = Modules.AFTERGLOW;
        if (Boolean.FALSE.equals(ready)) { say("Afterglow recording needs macOS or 64-bit Windows"); return; }
        if (!m.on()) { say("Turn on Afterglow in Solar Mods first"); return; }
        if (recordWanted) {
            recordWanted = false;
            job(() -> { endRecord(); say("Recording saved to recordings/"); });
            return;
        }
        var win = Minecraft.getInstance().getWindow();
        int[] in = size(win.getWidth(), win.getHeight());
        int[] o = outSize(in[0], in[1]);
        File f = new File(dir(), "Afterglow " + stamp() + ".mp4");
        int fps = m.fpsValue(), kbps = m.kbps();
        recordWanted = true;
        recordStart = System.currentTimeMillis();
        say("Recording · F9 to stop");
        job(() -> {
            if (Boolean.TRUE.equals(ready)) record = open(f.getAbsolutePath(), false, in[0], in[1], o[0], o[1], fps, kbps, 0);
            if (record == 0) { recordWanted = false; say("Couldn't start recording"); }
        });
    }

    /** Worker thread. */
    private static void endRecord() { if (record != 0) { close(record); record = 0; } }
    private static void endShadow() { if (shadow != 0 && !saving) { close(shadow); shadow = 0; } }

    private static void job(Runnable r) { queue.add(r); startWorker(); }

    public static void saveShadow() {
        var m = Modules.AFTERGLOW;
        if (!m.on() || !m.shadow.on() || shadow == 0) { say("Shadow rewind is off (Solar Mods > Afterglow)"); return; }
        if (saving) return;
        saving = true;
        final int seconds = m.length.get().intValue();
        final File out = new File(dir(), "Afterglow clip " + stamp() + ".mp4");
        say("Saving the last " + seconds + " s…");
        Thread t = new Thread(() -> {
            boolean ok = false;
            try {
                long h;
                synchronized (Afterglow.class) { h = shadow; }              // from here on the worker leaves it open
                ok = h != 0 && saveLast(h, out.getAbsolutePath(), seconds);
            } catch (Throwable ignored) {}
            say(ok ? "Clip saved: " + out.getName() : "Couldn't save the clip");
            saving = false;
        }, "Afterglow save");
        t.setDaemon(true);
        t.start();
    }

    public static void stopAll() {
        recordWanted = false;
        if (worker != null) job(() -> { endRecord(); endShadow(); });
    }

    /**
     * The size frames are recorded at. With Retina for menus only the game doubles its size whenever a menu opens:
     * those frames are halved, so a recording and the rewind go on through menus.
     */
    private static int[] size(int w, int h) {
        ClientSettings s = ClientSettings.get();
        boolean menu = RetinaSwitch.mac() && s.retina && s.lowResWorld && w > Minecraft.getInstance().getWindow().getScreenWidth() * 1.5f;
        return menu ? new int[]{w / 2, h / 2} : new int[]{w, h};
    }

    private static boolean shadowWanted() {
        var m = Modules.AFTERGLOW;
        return m != null && m.on() && m.shadow.on();
    }

    /** Render thread, once per frame before it is shown: true = read this frame back now. */
    public static boolean wantFrame(int w, int h) {
        if (!recordWanted && !shadowWanted()) return false;
        if (ready == null) startWorker();
        if (!Boolean.TRUE.equals(ready)) return false;
        long now = System.nanoTime();
        if (now - lastNs < 1_000_000_000L / Modules.AFTERGLOW.fpsValue() || inFlight.get() >= 3 || waiting.get() >= 3) return false;
        lastNs = now;
        return true;
    }

    /** Called with the mapped GPU copy (RGBA, bottom-up, 4 bytes a pixel): converted and queued for the encoder. */
    private static boolean firstFrame = true;
    public static void frame(ByteBuffer src, int w, int h, long ns) {
        if (firstFrame) { firstFrame = false; com.sunclient.SunClient.LOG.info("Afterglow: first frame {}x{}", w, h); }
        // the render thread only copies the mapped pixels; turning them into BGRA (and halving 2x frames) happens on
        // the encoder thread, which was ~9% of a frame on the render thread
        int size = w * h * 4;
        ByteBuffer raw = rawPool.poll();
        if (raw == null || raw.capacity() != size) raw = ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
        raw.clear();
        ByteBuffer in = src.duplicate();
        in.limit(Math.min(in.limit(), in.position() + size));
        raw.put(in);
        waiting.incrementAndGet();
        queue.add(new Object[]{raw, w, ns, h, Boolean.TRUE});
        startWorker();
    }

    private static final ArrayBlockingQueue<ByteBuffer> rawPool = new ArrayBlockingQueue<>(4);

    /** Raw RGBA from the GPU to the BGRA frame the encoder takes (at the recording size). */
    private static Object[] convert(Object[] f) {
        ByteBuffer src = ((ByteBuffer) f[0]).duplicate().order(ByteOrder.LITTLE_ENDIAN);
        int w = (Integer) f[1], h = (Integer) f[3];
        int[] to = size(w, h);
        int tw = to[0], th = to[1], size = tw * th * 4;
        ByteBuffer dst = pool.poll();
        if (dst == null || dst.capacity() != size) dst = ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
        dst.clear();
        if (tw == w) {
            for (int i = 0; i < size; i += 4) dst.putInt(i, bgra(src.getInt(i)));
        } else {
            int row = w * 4;
            for (int y = 0, i = 0; y < th; y++) for (int x = 0, a = y * 2 * row; x < tw; x++, a += 8, i += 4)
                dst.putInt(i, bgra(mid(mid(src.getInt(a), src.getInt(a + 4)), mid(src.getInt(a + row), src.getInt(a + row + 4)))));
        }
        rawPool.offer((ByteBuffer) f[0]);
        return new Object[]{dst, tw, f[2], th};
    }

    /** 0xAABBGGRR to 0xAARRGGBB, opaque. */
    private static int bgra(int p) { return (p & 0x0000FF00) | (p & 0xFF) << 16 | (p >> 16) & 0xFF | 0xFF000000; }
    /** The colour halfway between two, all four parts at once. */
    private static int mid(int a, int b) { return (a & b) + (((a ^ b) & 0xFEFEFEFE) >>> 1); }

    private static void startWorker() {
        if (worker != null) return;                     // render thread: never wait for the encoder's lock
        Thread t = new Thread(Afterglow::work, "Afterglow encoder");
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    private static void work() {
        boolean ok = false;
        try { ok = nativeOk(); } catch (Throwable t) { com.sunclient.SunClient.LOG.warn("Afterglow can't record here: {}", t.toString()); }
        ready = ok;
        while (true) {
            try {
                Object next = queue.poll(500, TimeUnit.MILLISECONDS);
                // pixels are converted before taking the lock (the render thread takes it to start / stop recordings)
                if (next instanceof Object[] raw && raw.length > 4) {
                    try { next = convert(raw); } catch (Throwable t) { waiting.decrementAndGet(); rawPool.offer((ByteBuffer) raw[0]); throw t; }
                }
                synchronized (Afterglow.class) {
                    if (next instanceof Runnable job) job.run();
                    else if (next != null) encode((Object[]) next);
                    if (!shadowWanted()) endShadow();
                }
            } catch (InterruptedException e) { return; } catch (Throwable t) {
                com.sunclient.SunClient.LOG.warn("Afterglow frame failed: {}", t.toString());
            }
        }
    }

    private static void encode(Object[] f) {
        ByteBuffer px = (ByteBuffer) f[0];
        int w = (Integer) f[1], h = (Integer) f[3];
        long ns = (Long) f[2];
        try {
            if (record != 0 && !fits(record, w, h)) {
                endRecord();
                recordWanted = false;
                say("Recording stopped: the window size changed");
            }
            if (shadow != 0 && !fits(shadow, w, h)) endShadow();
            if (shadow == 0 && !saving && shadowWanted()) {
                var m = Modules.AFTERGLOW;
                int[] o = outSize(w, h);
                shadow = open(new File(dir(), ".shadow").getAbsolutePath(), true, w, h, o[0], o[1], m.fpsValue(), m.kbps(), m.length.get().intValue());
                com.sunclient.SunClient.LOG.info("Afterglow: rewind started at {}x{}", w, h);
            }
            if (record != 0) write(record, px, w, h, ns);
            if (shadow != 0) write(shadow, px, w, h, ns);
        } finally {
            waiting.decrementAndGet();
            pool.offer(px);
        }
    }
}
