package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.module.mods.AfterglowMod;
import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.EXTFramebufferBlit;
import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;

import java.io.File;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * Afterglow's capture. Called right before every buffer swap (MixinMinecraft.updateDisplay), at most at the
 * chosen frame rate: the finished frame is read into one of two pixel-pack buffers without waiting, and the
 * other one (read a frame earlier, so the GPU is done with it) is handed to the native H.264 encoder. The same
 * frame feeds a manual recording and the shadow-rewind buffer.
 */
public final class Afterglow {
    private static long record, shadow;
    private static int capW, capH;
    private static final int[] pbo = {-1, -1};
    private static final long[] pboTime = new long[2];
    private static final boolean[] pboFull = new boolean[2];
    private static int pboSize, cur;
    private static long lastNs, recordStart;
    private static volatile String toast = "";
    private static volatile long toastUntil;
    private static volatile boolean saving;

    private Afterglow() {}

    // the native encoder: AVFoundation on macOS, Media Foundation on Windows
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

    static {
        // quitting while recording still finishes the file (an unfinished .mp4 has no index and won't play)
        Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
            public void run() { try { if (record != 0) { close(record); record = 0; } } catch (Throwable ignored) {} }
        }, "Afterglow finish"));
    }

    public static boolean recording() { return record != 0; }

    public static boolean saving() { return saving; }

    public static long recordingSeconds() { return record == 0 ? 0 : (System.currentTimeMillis() - recordStart) / 1000; }

    public static String toast() { return System.currentTimeMillis() < toastUntil ? toast : null; }

    private static void say(String s) { toast = s; toastUntil = System.currentTimeMillis() + 3000; }

    static File dir() { return new File(Minecraft.getMinecraft().mcDataDir, "recordings"); }

    public static void openFolder() {
        OS.openFolder(dir());
    }

    private static String stamp() { return new SimpleDateFormat("yyyy-MM-dd HH-mm-ss").format(new Date()); }

    private static int[] outSize(int w, int h) {
        AfterglowMod m = AfterglowMod.INSTANCE;
        int maxH = m.resolution.is("720p") ? 720 : m.resolution.is("1080p") ? 1080 : 100000;
        if (h <= maxH) return new int[]{w & ~1, h & ~1};
        return new int[]{Math.round(w * (maxH / (float) h)) & ~1, maxH & ~1};
    }

    // ------------------------------------------------------------------ controls (game thread)

    public static void toggleRecording() {
        AfterglowMod m = AfterglowMod.INSTANCE;
        if (!nativeOk()) { say("Afterglow recording needs macOS or 64-bit Windows"); return; }
        if (m == null || !m.isEnabled()) { say("Turn on Afterglow in Solar Mods first"); return; }
        if (record != 0) {
            long h = record;
            record = 0;
            close(h);
            say("Recording saved to recordings/");
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        int[] o = outSize(wide(mc), high(mc));
        File f = new File(dir(), "Afterglow " + stamp() + ".mp4");
        record = open(f.getAbsolutePath(), false, wide(mc), high(mc), o[0], o[1], m.fpsValue(), m.kbps(), 0);
        if (record == 0) { say("Couldn't start recording"); return; }
        capW = wide(mc); capH = high(mc);
        recordStart = System.currentTimeMillis();
        say("Recording · F9 to stop");
    }

    public static void saveShadow() {
        final AfterglowMod m = AfterglowMod.INSTANCE;
        if (m == null || !m.isEnabled() || !m.shadow.on() || shadow == 0) { say("Shadow rewind is off (Solar Mods > Afterglow)"); return; }
        if (saving) return;
        saving = true;
        final long h = shadow;
        final int seconds = m.length.getInt();
        final File out = new File(dir(), "Afterglow clip " + stamp() + ".mp4");
        say("Saving the last " + seconds + " s…");
        Thread t = new Thread(new Runnable() {
            public void run() {
                boolean ok = false;
                try { ok = saveLast(h, out.getAbsolutePath(), seconds); } catch (Throwable ignored) {}
                say(ok ? "Clip saved: " + out.getName() : "Couldn't save the clip");
                saving = false;
            }
        }, "Afterglow save");
        t.setDaemon(true);
        t.start();
    }

    public static void stopAll() {
        if (record != 0) { close(record); record = 0; }
        if (shadow != 0 && !saving) { close(shadow); shadow = 0; }
    }

    // ------------------------------------------------------------------ capture (game thread, before swap)

    public static void frame() {
        AfterglowMod m = AfterglowMod.INSTANCE;
        if (m == null || !nativeOk()) return;
        Minecraft mc = Minecraft.getMinecraft();
        boolean wantShadow = m.isEnabled() && m.shadow.on();
        if (!wantShadow && shadow != 0 && !saving) { close(shadow); shadow = 0; }
        if (record == 0 && !wantShadow) return;
        long now = System.nanoTime();
        if (now - lastNs < 1_000_000_000L / m.fpsValue()) return;
        lastNs = now;

        int w = wide(mc), h = high(mc);
        if (w != capW || h != capH) {                       // window changed size (fullscreen, Retina menus)
            if (record != 0) { close(record); record = 0; say("Recording stopped: the window size changed"); }
            if (shadow != 0 && !saving) { close(shadow); shadow = 0; }
            capW = w; capH = h;
            pboFull[0] = pboFull[1] = false;
        }
        // the size changed while a clip was being saved: that buffer can only go now
        if (shadow != 0 && !saving && !fits(shadow, w, h)) { close(shadow); shadow = 0; }
        if (wantShadow && shadow == 0 && !saving) {
            int[] o = outSize(w, h);
            shadow = open(new File(dir(), ".shadow").getAbsolutePath(), true, w, h, o[0], o[1], m.fpsValue(), m.kbps(), m.length.getInt());
        }

        int size = w * h * 4;
        if (pbo[0] < 0 || size != pboSize) {
            for (int i = 0; i < 2; i++) {
                if (pbo[i] < 0) pbo[i] = GL15.glGenBuffers();
                GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[i]);
                GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, size, GL15.GL_STREAM_READ);
                pboFull[i] = false;
            }
            pboSize = size;
        }
        // read this frame into one buffer (no wait)...
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[cur]);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 4);
        int from = w == mc.displayWidth ? -1 : halve(mc, w, h);
        GL11.glReadPixels(0, 0, w, h, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, 0L);
        if (from >= 0) EXTFramebufferObject.glBindFramebufferEXT(EXTFramebufferObject.GL_FRAMEBUFFER_EXT, from);
        pboTime[cur] = now;
        pboFull[cur] = true;
        // ...and encode the previous one, which the GPU has finished by now
        int prev = cur ^ 1;
        if (pboFull[prev]) {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pbo[prev]);
            ByteBuffer px = GL15.glMapBuffer(GL21.GL_PIXEL_PACK_BUFFER, GL15.GL_READ_ONLY, size, null);
            if (px != null) {
                if (record != 0) write(record, px, w, h, pboTime[prev]);
                if (shadow != 0) write(shadow, px, w, h, pboTime[prev]);
                GL15.glUnmapBuffer(GL21.GL_PIXEL_PACK_BUFFER);
            }
            pboFull[prev] = false;
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        cur = prev;
    }

    // Retina "Menus only": the window has twice the pixels of the world, so frames are halved first and a recording
    // stays as big and as cheap as at 1x
    private static int halfFbo, halfTex, halfW, halfH;

    private static int wide(Minecraft mc) { return Retina.halfWorld() ? mc.displayWidth / 2 : mc.displayWidth; }

    private static int high(Minecraft mc) { return Retina.halfWorld() ? mc.displayHeight / 2 : mc.displayHeight; }

    /** Copies the frame at half its size and leaves that bound for reading; returns the framebuffer to bind again. */
    private static int halve(Minecraft mc, int w, int h) {
        int from = GL11.glGetInteger(EXTFramebufferObject.GL_FRAMEBUFFER_BINDING_EXT);
        if (halfFbo == 0) { halfFbo = EXTFramebufferObject.glGenFramebuffersEXT(); halfTex = GL11.glGenTextures(); }
        if (w != halfW || h != halfH) {
            halfW = w; halfH = h;
            net.minecraft.client.renderer.GlStateManager.bindTexture(halfTex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, (ByteBuffer) null);
            EXTFramebufferObject.glBindFramebufferEXT(EXTFramebufferObject.GL_FRAMEBUFFER_EXT, halfFbo);
            EXTFramebufferObject.glFramebufferTexture2DEXT(EXTFramebufferObject.GL_FRAMEBUFFER_EXT, EXTFramebufferObject.GL_COLOR_ATTACHMENT0_EXT, GL11.GL_TEXTURE_2D, halfTex, 0);
        }
        EXTFramebufferObject.glBindFramebufferEXT(EXTFramebufferBlit.GL_READ_FRAMEBUFFER_EXT, from);
        EXTFramebufferObject.glBindFramebufferEXT(EXTFramebufferBlit.GL_DRAW_FRAMEBUFFER_EXT, halfFbo);
        EXTFramebufferBlit.glBlitFramebufferEXT(0, 0, mc.displayWidth, mc.displayHeight, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        EXTFramebufferObject.glBindFramebufferEXT(EXTFramebufferObject.GL_FRAMEBUFFER_EXT, halfFbo);
        return from;
    }
}
