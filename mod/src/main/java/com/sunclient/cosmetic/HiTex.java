package com.sunclient.cosmetic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.resources.IResourceManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Cosmetic textures. Every one is painted with vector drawing at its full size (4096 px on the long side) on a worker
 * thread, mipmapped there, and uploaded a slice per frame so nothing hitches. Until the full one is in, a small copy
 * painted from the same art is shown. Card grids ask for the small copy only ({@link #thumbs}), so a page of 20 capes
 * doesn't hold 20 full-size textures. Full textures nobody drew for a while are freed, and the oldest go first when
 * they'd pass the memory budget.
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
        final String key;
        final Painter painter;
        final int w, h;
        int thumbId = -1, fullId = -1, fullBytes;
        boolean thumbQueued, fullQueued;
        long lastFullUse;
        // a finished paint waiting to be uploaded: mip levels (ARGB) and their sizes
        int[][] levels;
        int[] lw, lh;
        boolean full;
        // a full upload in progress
        int upId = -1, upLevel, upRow;
        Obj obj;
        ResourceLocation loc;

        Tex(String key, Painter p, int w, int h) { this.key = key; this.painter = p; this.w = w; this.h = h; }
    }

    private static final Map<String, Tex> ALL = new HashMap<String, Tex>();
    private static final ConcurrentLinkedQueue<Tex> READY = new ConcurrentLinkedQueue<Tex>();
    private static final List<Tex> UPLOADING = new ArrayList<Tex>();
    private static IntBuffer staging;
    private static int white = -1;
    private static long usedBytes;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, new ThreadFactory() {
        int n;
        public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "sun-cosmetic-paint-" + (++n));
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY + 1);
            return t;
        }
    });

    private static Tex tex(String key, int w, int h, Painter p) {
        Tex t = ALL.get(key);
        if (t == null) { t = new Tex(key, p, w, h); ALL.put(key, t); }
        return t;
    }

    /** The best texture id there is right now for this art (0 while nothing is painted yet), starting what's missing. */
    public static int id(String key, int w, int h, Painter p) {
        Tex t = tex(key, w, h, p);
        if (t.thumbId < 0 && !t.thumbQueued) queue(t, false);
        if (!thumbs) {
            t.lastFullUse = System.currentTimeMillis();
            if (t.fullId < 0 && !t.fullQueued && t.thumbId >= 0) queue(t, true);
        }
        if (!thumbs && t.fullId >= 0) return t.fullId;
        return t.thumbId >= 0 ? t.thumbId : whiteId();
    }

    /** Binds the art (white until it's painted). */
    public static void bind(String key, int w, int h, Painter p) { GlStateManager.bindTexture(id(key, w, h, p)); }

    /** The same art as a ResourceLocation, for code that binds through Minecraft's texture manager (capes). */
    public static ResourceLocation location(String key, int w, int h, Painter p) {
        Tex t = tex(key, w, h, p);
        if (t.loc == null) {
            t.obj = new Obj(t);
            t.loc = new ResourceLocation("sunclient", "cosmetic/" + key.replaceAll("[^a-z0-9_./-]", "_"));
            Minecraft.getMinecraft().getTextureManager().loadTexture(t.loc, t.obj);
        }
        id(key, w, h, p);       // starts painting / marks it used
        return t.loc;
    }

    /** Has the full size arrived (for tests and the preview label)? */
    public static boolean ready(String key) { Tex t = ALL.get(key); return t != null && t.fullId >= 0; }

    private static void queue(final Tex t, final boolean full) {
        if (full) t.fullQueued = true; else t.thumbQueued = true;
        POOL.execute(new Runnable() { public void run() {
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
                done.full = full;
                READY.add(done);
            } catch (Throwable e) {
                com.sunclient.SunClient.LOG.warn("Cosmetic texture {} failed", t.key, e);
            }
        } });
    }

    /** Mip levels down to 1 x 1, colour weighted by alpha so see-through edges don't go dark. */
    private static void mips(Tex out, int[] px, int w, int h) {
        List<int[]> lv = new ArrayList<int[]>();
        List<Integer> ws = new ArrayList<Integer>(), hs = new ArrayList<Integer>();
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
                    int oa = (int) (a / 4);
                    if (a == 0) { n[y * nw + x] = 0; continue; }
                    n[y * nw + x] = oa << 24 | (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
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
            if (!r.full) {
                if (t.thumbId >= 0) GL11.glDeleteTextures(t.thumbId);
                t.thumbId = create(r.levels.length);
                for (int l = 0; l < r.levels.length; l++) upload(l, r.lw[l], r.lh[l], r.levels[l], 0, r.lh[l], true);
            } else {
                t.levels = r.levels; t.lw = r.lw; t.lh = r.lh;
                t.upId = create(r.levels.length);
                for (int l = 0; l < r.levels.length; l++)
                    GL11.glTexImage2D(GL11.GL_TEXTURE_2D, l, GL11.GL_RGBA, t.lw[l], t.lh[l], 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, (IntBuffer) null);
                t.upLevel = 0; t.upRow = 0;
                UPLOADING.add(t);
            }
        }
        for (int i = 0; i < UPLOADING.size() && budget > 0; ) {
            Tex t = UPLOADING.get(i);
            GlStateManager.bindTexture(t.upId);
            while (budget > 0 && t.upLevel < t.levels.length) {
                int lw = t.lw[t.upLevel], lh = t.lh[t.upLevel];
                int rows = (int) Math.max(1, Math.min(lh - t.upRow, budget / (lw * 4L)));
                upload(t.upLevel, lw, lh, t.levels[t.upLevel], t.upRow, rows, false);
                budget -= rows * lw * 4L;
                t.upRow += rows;
                if (t.upRow >= lh) { t.upLevel++; t.upRow = 0; }
            }
            if (t.upLevel >= t.levels.length) {
                long bytes = 0;
                for (int l = 0; l < t.levels.length; l++) bytes += t.lw[l] * (long) t.lh[l] * 4;
                if (t.fullId >= 0) { GL11.glDeleteTextures(t.fullId); usedBytes -= t.fullBytes; }
                t.fullId = t.upId; t.fullBytes = (int) Math.min(Integer.MAX_VALUE, bytes); usedBytes += bytes;
                t.upId = -1; t.levels = null; t.lw = null; t.lh = null;
                UPLOADING.remove(i);
            } else i++;
        }
        evict();
    }

    private static void evict() {
        long now = System.currentTimeMillis();
        for (Tex t : ALL.values()) {
            if (t.fullId >= 0 && now - t.lastFullUse > IDLE_MS) drop(t);
        }
        while (usedBytes > BUDGET) {
            Tex oldest = null;
            for (Tex t : ALL.values()) if (t.fullId >= 0 && (oldest == null || t.lastFullUse < oldest.lastFullUse)) oldest = t;
            if (oldest == null) break;
            drop(oldest);
        }
    }

    private static void drop(Tex t) {
        GL11.glDeleteTextures(t.fullId);
        usedBytes -= t.fullBytes;
        t.fullId = -1;
        t.fullBytes = 0;
        t.fullQueued = false;
    }

    private static int create(int levels) {
        int id = GL11.glGenTextures();
        GlStateManager.bindTexture(id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, levels - 1);
        return id;
    }

    /** Rows {@code from .. from + rows} of a level; {@code whole} = allocate and fill the level in one go. */
    private static void upload(int level, int w, int h, int[] px, int from, int rows, boolean whole) {
        int n = w * rows;
        if (staging == null || staging.capacity() < n) staging = BufferUtils.createIntBuffer(Math.max(n, 1 << 20));
        staging.clear();
        staging.put(px, from * w, n);
        staging.flip();
        GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GL11.glPixelStorei(GL11.GL_UNPACK_ALIGNMENT, 4);
        if (whole) GL11.glTexImage2D(GL11.GL_TEXTURE_2D, level, GL11.GL_RGBA, w, h, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, staging);
        else GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, level, 0, from, w, rows, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, staging);
    }

    /** A plain white texture, for untextured meshes and art that isn't painted yet. */
    public static int whiteId() {
        if (white < 0) {
            white = create(1);
            upload(0, 4, 4, filled(16), 0, 4, true);
        }
        return white;
    }

    private static int[] filled(int n) { int[] a = new int[n]; java.util.Arrays.fill(a, 0xFFFFFFFF); return a; }

    /** Hands Minecraft's texture manager whichever copy is best at the moment. */
    private static final class Obj extends AbstractTexture {
        /** OptiFine adds this field for shaders and remembers the first id it saw; null without OptiFine. */
        private static final java.lang.reflect.Field SHADER_IDS = shaderIds();
        private final Tex t;
        private int last = -1;
        Obj(Tex t) { this.t = t; }
        private static java.lang.reflect.Field shaderIds() {
            try { return AbstractTexture.class.getField("multiTex"); } catch (Exception e) { return null; }
        }
        public void setBlurMipmap(boolean blur, boolean mip) {}
        public void restoreLastBlurMipmap() {}
        public void loadTexture(IResourceManager m) {}
        public int getGlTextureId() {
            int id = id(t.key, t.w, t.h, t.painter);
            if (id != last && SHADER_IDS != null) try { SHADER_IDS.set(this, null); } catch (IllegalAccessException ignored) {}
            return last = id;
        }
    }
}
