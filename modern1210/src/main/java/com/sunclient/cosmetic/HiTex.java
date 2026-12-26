package com.sunclient.cosmetic;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cosmetic textures (same as 1.8.9's): every one is painted with vector drawing at its full size (4096 px on the long
 * side) on a worker thread, mipmapped there, and uploaded a slice per frame so nothing hitches. Until the full one is
 * in, a small copy painted from the same art is shown. Card grids ask for the small copy only ({@link #thumbs}). Full
 * textures nobody drew for a while are freed, and the oldest go first past the memory budget.
 */
public final class HiTex {
    private HiTex() {}

    public interface Painter {
        void paint(Graphics2D g, int w, int h);

        /** Optional pixel pass after the drawing (grain, glow, noise), on the ARGB pixels. */
        default void post(int[] px, int w, int h) {}
    }

    /** While true (drawing card art), only the small copies are used and no full texture is started. */
    public static boolean thumbs;

    private static final int THUMB_DIV = 8;
    private static final long BUDGET = 640L << 20, IDLE_MS = 45000, SLICE_BYTES = 6 << 20;

    private static final class Tex {
        final String key, path;
        final Painter painter;
        final int w, h;
        ResourceLocation thumb, full, uploading;
        HiGpu up;
        long fullBytes;
        boolean thumbQueued, fullQueued;
        long lastFullUse;
        int[][] levels;
        int[] lw, lh;
        boolean isFull;
        int upLevel, upRow, generation;

        Tex(String key, Painter p, int w, int h) {
            this.key = key; this.painter = p; this.w = w; this.h = h;
            this.path = "cosmetic/" + key.toLowerCase().replaceAll("[^a-z0-9_./-]", "_");
        }
    }

    private static final Map<String, Tex> ALL = new HashMap<>();
    private static final ConcurrentLinkedQueue<Tex> READY = new ConcurrentLinkedQueue<>();
    private static final List<Tex> UPLOADING = new ArrayList<>();
    private static ResourceLocation white;
    private static long usedBytes;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "sun-cosmetic-paint");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    private static Tex tex(String key, int w, int h, Painter p) {
        Tex t = ALL.get(key);
        if (t == null) { t = new Tex(key, p, w, h); ALL.put(key, t); }
        return t;
    }

    /** The best texture there is right now for this art (white while nothing is painted yet), starting what's missing. */
    public static ResourceLocation id(String key, int w, int h, Painter p) {
        Tex t = tex(key, w, h, p);
        if (t.thumb == null && !t.thumbQueued) queue(t, false);
        if (!thumbs) {
            t.lastFullUse = System.currentTimeMillis();
            if (t.full == null && !t.fullQueued && t.thumb != null) queue(t, true);
        }
        if (!thumbs && t.full != null) return t.full;
        return t.thumb != null ? t.thumb : white();
    }

    /** Binds the art for the next shapes (white until it's painted). */
    public static void bind(String key, int w, int h, Painter p) { GL.bind(id(key, w, h, p)); }

    /** The art's texture for code outside GL (capes on the vanilla cape layer). */
    public static ResourceLocation location(String key, int w, int h, Painter p) { return id(key, w, h, p); }

    public static boolean ready(String key) { Tex t = ALL.get(key); return t != null && t.full != null; }

    private static void queue(final Tex t, final boolean full) {
        if (full) t.fullQueued = true; else t.thumbQueued = true;
        POOL.execute(() -> {
            try {
                int w = full ? t.w : Math.max(16, t.w / THUMB_DIV), h = full ? t.h : Math.max(16, t.h / THUMB_DIV);
                BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = img.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
                g.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
                t.painter.paint(g, w, h);
                g.dispose();
                int[] px = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
                t.painter.post(px, w, h);
                Tex done = new Tex(t.key, t.painter, t.w, t.h);
                mips(done, px, w, h);
                done.isFull = full;
                READY.add(done);
            } catch (Throwable e) {
                com.sunclient.SunClient.LOG.warn("Cosmetic texture {} failed", t.key, e);
            }
        });
    }

    /** Mip levels down to 1 x 1, colour weighted by alpha so see-through edges don't go dark. */
    private static void mips(Tex out, int[] px, int w, int h) {
        List<int[]> lv = new ArrayList<>();
        List<Integer> ws = new ArrayList<>(), hs = new ArrayList<>();
        lv.add(px); ws.add(w); hs.add(h);
        while (w > 1 || h > 1) {
            int nw = Math.max(1, w / 2), nh = Math.max(1, h / 2);
            int[] n = new int[nw * nh];
            for (int y = 0; y < nh; y++) {
                for (int x = 0; x < nw; x++) {
                    long a = 0, r = 0, g = 0, b = 0;
                    for (int k = 0; k < 4; k++) {
                        int sx = Math.min(w - 1, x * 2 + (k & 1)), sy = Math.min(h - 1, y * 2 + (k >> 1));
                        int c = px[sy * w + sx], ca = c >>> 24;
                        a += ca; r += ((c >> 16) & 255) * ca; g += ((c >> 8) & 255) * ca; b += (c & 255) * ca;
                    }
                    if (a == 0) { n[y * nw + x] = 0; continue; }
                    n[y * nw + x] = (int) (a / 4) << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
                }
            }
            px = n; w = nw; h = nh;
            lv.add(px); ws.add(w); hs.add(h);
        }
        out.levels = lv.toArray(new int[0][]);
        out.lw = new int[ws.size()];
        out.lh = new int[hs.size()];
        for (int i = 0; i < ws.size(); i++) { out.lw[i] = ws.get(i); out.lh[i] = hs.get(i); }
    }

    /** Once a frame on the render thread: uploads (a slice at a time) and frees what nobody uses. */
    public static void frame() {
        long budget = SLICE_BYTES;
        Tex r;
        while ((r = READY.poll()) != null) {
            Tex t = ALL.get(r.key);
            if (t == null) continue;
            if (!r.isFull) {
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath("sunclient", t.path + "_thumb");
                HiGpu g = new HiGpu("Sun Client " + t.key, r.lw[0], r.lh[0], r.levels.length);
                for (int l = 0; l < r.levels.length; l++) g.write(rgba(r.levels[l], 0, r.lw[l] * r.lh[l]), l, 0, r.lw[l], r.lh[l]);
                Minecraft.getInstance().getTextureManager().register(id, g);
                t.thumb = id;
            } else {
                t.levels = r.levels; t.lw = r.lw; t.lh = r.lh;
                t.generation++;
                t.uploading = ResourceLocation.fromNamespaceAndPath("sunclient", t.path + "_" + t.generation);
                t.up = new HiGpu("Sun Client " + t.key, t.lw[0], t.lh[0], t.levels.length);
                t.upLevel = 0; t.upRow = 0;
                UPLOADING.add(t);
            }
        }
        for (int i = 0; i < UPLOADING.size() && budget > 0; ) {
            Tex t = UPLOADING.get(i);
            while (budget > 0 && t.upLevel < t.levels.length) {
                int lw = t.lw[t.upLevel], lh = t.lh[t.upLevel];
                int rows = (int) Math.max(1, Math.min(lh - t.upRow, budget / (lw * 4L)));
                t.up.write(rgba(t.levels[t.upLevel], t.upRow * lw, rows * lw), t.upLevel, t.upRow, lw, rows);
                budget -= rows * lw * 4L;
                t.upRow += rows;
                if (t.upRow >= lh) { t.upLevel++; t.upRow = 0; }
            }
            if (t.upLevel >= t.levels.length) {
                long bytes = 0;
                for (int l = 0; l < t.levels.length; l++) bytes += t.lw[l] * (long) t.lh[l] * 4;
                if (t.full != null) drop(t);
                Minecraft.getInstance().getTextureManager().register(t.uploading, t.up);
                t.full = t.uploading; t.fullBytes = bytes; usedBytes += bytes;
                t.up = null; t.uploading = null; t.levels = null; t.lw = null; t.lh = null;
                UPLOADING.remove(i);
            } else i++;
        }
        evict();
    }

    private static ByteBuffer staging;

    /** ARGB ints → RGBA bytes. */
    private static ByteBuffer rgba(int[] px, int from, int count) {
        if (staging == null || staging.capacity() < count * 4) staging = ByteBuffer.allocateDirect(Math.max(count * 4, 4 << 20)).order(ByteOrder.LITTLE_ENDIAN);
        staging.clear();
        IntBuffer ib = staging.asIntBuffer();
        for (int i = 0; i < count; i++) {
            int c = px[from + i];
            ib.put((c & 0xFF00FF00) | (c >> 16 & 0xFF) | (c & 0xFF) << 16);       // little endian: bytes R G B A
        }
        staging.limit(count * 4);
        return staging;
    }

    private static void evict() {
        long now = System.currentTimeMillis();
        for (Tex t : ALL.values()) if (t.full != null && now - t.lastFullUse > IDLE_MS) { drop(t); t.fullQueued = false; }
        while (usedBytes > BUDGET) {
            Tex oldest = null;
            for (Tex t : ALL.values()) if (t.full != null && (oldest == null || t.lastFullUse < oldest.lastFullUse)) oldest = t;
            if (oldest == null) break;
            drop(oldest);
            oldest.fullQueued = false;
        }
    }

    private static void drop(Tex t) {
        Minecraft.getInstance().getTextureManager().release(t.full);
        usedBytes -= t.fullBytes;
        t.full = null;
        t.fullBytes = 0;
    }

    /** A plain white texture, for untextured meshes and art that isn't painted yet. */
    public static ResourceLocation white() {
        if (white == null) {
            white = ResourceLocation.fromNamespaceAndPath("sunclient", "cosmetic/white");
            HiGpu g = new HiGpu("Sun Client white", 4, 4, 1);
            int[] w = new int[16];
            java.util.Arrays.fill(w, 0xFFFFFFFF);
            g.write(rgba(w, 0, 16), 0, 0, 4, 4);
            Minecraft.getInstance().getTextureManager().register(white, g);
        }
        return white;
    }

    /** 1.8.9 name, for code that binds the blank texture. */
    public static ResourceLocation whiteId() { return white(); }
}
