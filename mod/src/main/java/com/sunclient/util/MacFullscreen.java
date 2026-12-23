package com.sunclient.util;

import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sunclient.SunClient;
import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;

/**
 * macOS fullscreen that doesn't freeze or crash.
 *
 * LWJGL 2.9.2 (what 1.8.9 uses on Mac) changes the window from the game thread. Current macOS only allows
 * that on the main thread, so {@code Display.setFullscreen} goes black and {@code Display.setResizable}
 * aborts the game. Instead we ask AppKit, on its main thread, to do what the green window button does:
 * {@code [window performSelectorOnMainThread:@selector(toggleFullScreen:) withObject:nil waitUntilDone:NO]}.
 * LWJGL then just sees a window resize. Uses JNA, which Minecraft 1.8.9 already ships.
 */
public final class MacFullscreen {
    private static final long FULLSCREEN_MASK = 1L << 14; // NSWindowStyleMaskFullScreen
    private static Boolean available;
    private static Function msgSend;
    private static NativeLibrary objc;

    private MacFullscreen() {}

    public static boolean isMac() {
        return System.getProperty("os.name", "").toLowerCase().contains("mac");
    }

    public static synchronized boolean available() {
        if (available == null) {
            if (isMac() && MacNative.ok()) { available = true; return true; }   // Sun's own helper (works natively too)
            try {
                if (!isMac()) throw new IllegalStateException("not macOS");
                objc = NativeLibrary.getInstance("objc");
                msgSend = objc.getFunction("objc_msgSend");
                available = true;     // the window may not exist yet at startup; set() waits for it
            } catch (Throwable t) {
                SunClient.LOG.warn("Native macOS fullscreen unavailable: {}", t.toString());
                available = false;
            }
        }
        return available;
    }

    private static Pointer cls(String name) {
        return (Pointer) objc.getFunction("objc_getClass").invoke(Pointer.class, new Object[]{name});
    }

    private static Pointer sel(String name) {
        return (Pointer) objc.getFunction("sel_registerName").invoke(Pointer.class, new Object[]{name});
    }

    private static Pointer send(Pointer target, String selector, Object... args) {
        Object[] all = new Object[args.length + 2];
        all[0] = target;
        all[1] = sel(selector);
        System.arraycopy(args, 0, all, 2, args.length);
        return (Pointer) msgSend.invoke(Pointer.class, all);
    }

    /** The game window: the app's main window, else its first window. */
    private static Pointer window() {
        Pointer app = send(cls("NSApplication"), "sharedApplication");
        if (app == null) return null;
        Pointer w = send(app, "mainWindow");
        if (w == null) w = send(app, "keyWindow");
        if (w == null) {
            Pointer windows = send(app, "windows");
            if (windows != null && Pointer.nativeValue(send(windows, "count")) > 0) w = send(windows, "objectAtIndex:", 0L);
        }
        return w;
    }

    public static boolean hasWindow() { return MacNative.ok() ? MacNative.hasWindow() : window() != null; }

    public static boolean isFullscreen() {
        if (MacNative.ok()) return MacNative.isFullscreen();
        Pointer w = window();
        return w != null && (Pointer.nativeValue(send(w, "styleMask")) & FULLSCREEN_MASK) != 0;
    }

    /** Enters or leaves macOS fullscreen (same as the green window button). */
    private static Boolean pending;
    private static int frames;

    public static void set(boolean fullscreen) {
        // macOS ignores the request until the window is on screen, so at startup wait for the first frames
        if (!hasWindow() || frames < 30) { pending = fullscreen; return; }
        pending = null;
        if (isFullscreen() == fullscreen) return;
        quietUntil = System.currentTimeMillis() + 1200;
        beginSwitch(fullscreen);
        if (MacNative.ok()) { MacNative.toggleFullscreen(); return; }
        send(window(), "performSelectorOnMainThread:withObject:waitUntilDone:", sel("toggleFullScreen:"), Pointer.NULL, 0);
    }

    private static long quietUntil;
    private static Boolean lastFullscreen;
    private static long lastStyleCheck;
    private static int lastW, lastH;

    private static boolean quiet;

    // A switch in progress: frames stay quiet until the window really is in the new state, has a new size and
    // that size has held for a moment (macOS can start the animation well after we ask, and drawing while
    // AppKit resizes the view crashed Apple's GL driver in glDrawArrays). Gives up after 5 s.
    private static Boolean switchTarget;
    private static int switchFromW, switchFromH;
    private static long switchDeadline, lastSizeChange, lastPoints;
    private static int seenW, seenH;            // the view itself, asked while a switch is going on

    private static void beginSwitch(boolean target) {
        long now = System.currentTimeMillis();
        switchTarget = target;
        seenW = seenH = 0;
        switchFromW = org.lwjgl.opengl.Display.getWidth();
        switchFromH = org.lwjgl.opengl.Display.getHeight();
        switchDeadline = now + 5000;
        lastSizeChange = now;
    }

    /**
     * Called at the start of every frame. While the window is switching in or out of fullscreen (from us or
     * the green button), drawing to the window itself (the frame's clear and the final copy) can crash Apple's
     * OpenGL driver mid-resize, so those are skipped for a moment. Rendering into the game's own framebuffer
     * carries on.
     */
    private static long lastMeasure;
    private static boolean drawable2x, settled;
    private static int measuredFor;

    public static void frameStart() {
        if (!available()) { quiet = false; return; }
        if (frames < 1000) frames++;
        if (pending != null && frames >= 30 && hasWindow()) set(pending);
        // make the drawable 2x (Retina on) or 1x (off) once the window is up, then keep measuring it so the
        // game is always sized to the drawable it really has (see Retina.scale and MixinMinecraft)
        // Retina "Menus only": 2x while no world is loaded (title screen, server list, settings), 1x in a world,
        // because presenting a 2x surface every frame costs ~2.5 ms on Apple GPUs (624 -> 228 FPS)
        boolean want = forced != null ? forced : Retina.wanted();
        boolean switched = false;
        if (frames == 5 || (frames >= 60 && (!settled || want != drawable2x) && switchTarget == null && !inTransition())) {
            if (MacNative.refreshDrawable(want)) {
                drawable2x = want;
                if (frames >= 60) settled = true;
                switched = true;
                checkSoon(300);
                if (frames > 60) quietUntil = Math.max(quietUntil, System.currentTimeMillis() + 250);
            }
        }
        long t = System.currentTimeMillis();
        int dw = org.lwjgl.opengl.Display.getWidth(), dh = org.lwjgl.opengl.Display.getHeight();
        if (frames >= 5 && (switched || t - lastMeasure >= 500 || dw != measuredFor)) {
            lastMeasure = t;
            measuredFor = dw;
            int[] size = MacNative.drawableSize();
            if (size != null) Retina.measured(size[0], dw);
        }
        long now = System.currentTimeMillis();
        // Asking AppKit about the window costs several JNA calls; at 800+ FPS doing that every frame showed up
        // as ~4% of frame time. A size change (cheap to read) or 100 ms passing triggers the real check.
        int cw = org.lwjgl.opengl.Display.getWidth(), ch = org.lwjgl.opengl.Display.getHeight();
        if (now - lastStyleCheck >= 100 || cw != lastW || ch != lastH) {
            lastStyleCheck = now;
            boolean fs = isFullscreen();
            if (lastFullscreen != null && fs != lastFullscreen) {
                quietUntil = Math.max(quietUntil, now + 1200);
                if (switchTarget == null) {           // the green button or a system shortcut
                    beginSwitch(fs);
                    switchFromW = lastW;
                    switchFromH = lastH;
                }
            }
            lastFullscreen = fs;
        }
        int w = org.lwjgl.opengl.Display.getWidth(), h = org.lwjgl.opengl.Display.getHeight();
        if ((w != lastW || h != lastH) && lastW != 0) {
            quietUntil = Math.max(quietUntil, now + 400);
            lastSizeChange = now;
            checkSoon(600);
        }
        if (switchTarget != null) {
            if (now - lastPoints >= 50) {
                lastPoints = now;
                long p = MacNative.points();
                if (p != 0) {
                    int pw = (int) (p >>> 32), ph = (int) p;
                    if (seenW != 0 && (pw != seenW || ph != seenH)) lastSizeChange = now;
                    seenW = pw;
                    seenH = ph;
                }
            }
            int sw = seenW != 0 ? seenW : w, sh = seenH != 0 ? seenH : h;
            boolean done = lastFullscreen != null && lastFullscreen.booleanValue() == switchTarget.booleanValue()
                    && (sw != switchFromW || sh != switchFromH) && now - lastSizeChange >= 400;
            if (done || now > switchDeadline) switchTarget = null;
            else quietUntil = Math.max(quietUntil, now + 50);
        }
        lastW = w;
        lastH = h;
        quiet = now < quietUntil;
        net.minecraft.client.Minecraft game = net.minecraft.client.Minecraft.getMinecraft();
        if (tell && game.thePlayer != null) {
            tell = false;
            game.thePlayer.addChatMessage(new net.minecraft.util.ChatComponentText("\u00a76\u2600 Sun Client \u00a7fThis Mac keeps the game at Retina size, which costs FPS. Retina is now off: restart the game once for full FPS."));
        }
        if (LOG) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
            String line = "window " + w + "x" + h + ", game " + mc.displayWidth + "x" + mc.displayHeight + ", scale " + Retina.scale()
                    + (quiet ? ", quiet" : "") + (switchTarget != null ? ", switching" : "") + ", world " + (mc.theWorld != null);
            if (!line.equals(said)) SunClient.LOG.info("[size] {} {}", now % 1000000, said = line);
        }
        if (checkAt != 0 && now >= checkAt && !inTransition() && switchTarget == null && frames >= 60) {
            checkAt = 0;
            checkSurface(w, h);
        }
    }

    // ------------------------------------------------------------------ is the surface what we asked for?

    private static final boolean LOG = Boolean.getBoolean("sun.retina.log");
    private static String said;

    /** When to look at the surface next (0 = not planned), how often it was wrong, and the size that has to do. */
    private static long checkAt;
    private static int wrong;
    private static Boolean forced;
    private static boolean again, tell;

    private static void checkSoon(long ms) { checkAt = System.currentTimeMillis() + ms; again = true; }

    /**
     * On some Macs the surface stays 2x after it was told to be 1x (or the other way round) while AppKit reports the new
     * size. The game then played in the bottom-left quarter of the window with the old picture frozen around it. So the
     * pixels decide: first the surface is made anew, and if that doesn't help the game takes the size the surface has.
     */
    private static void checkSurface(int w, int h) {
        if (!MacNative.ok() || w < 32 || h < 32) return;
        boolean big = Retina.scale() > 1.5f, real;
        try { real = drawsAt(w + w / 2, h + h / 2); } catch (RuntimeException e) { return; }
        if (LOG) SunClient.LOG.info("GL surface check: expected {}, is {}", big ? "2x" : "1x", real ? "2x" : "1x");
        if (real == big) {
            if (again) { checkAt = System.currentTimeMillis() + 1500; again = false; }      // macOS can change it a little later
            return;
        }
        if (++wrong <= 2) {
            SunClient.LOG.warn("The GL surface is {} but should be {}: making a new one", real ? "2x" : "1x", big ? "2x" : "1x");
            MacNative.newSurface(drawable2x);
        } else if (forced == null) {
            SunClient.LOG.warn("The GL surface stays {}: the game uses that size from now on", real ? "2x" : "1x");
            forced = real;
            if (real && Retina.enabled()) {          // 2x costs more than half the FPS: make the next window plain 1x
                com.sunclient.config.ClientSettings.get().retina = false;
                com.sunclient.config.ClientSettings.get().save();
                tell = true;
            }
            MacNative.refreshDrawable(real);
            drawable2x = real;
        } else return;
        lastMeasure = 0;
        checkSoon(300);
    }

    /** Whether the window's back buffer has a pixel at (x, y): writes two colours there and reads them back. */
    private static boolean drawsAt(int x, int y) {
        int fb = GL11.glGetInteger(EXTFramebufferObject.GL_FRAMEBUFFER_BINDING_EXT), pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        if (fb != 0) EXTFramebufferObject.glBindFramebufferEXT(EXTFramebufferObject.GL_FRAMEBUFFER_EXT, 0);
        if (pack != 0) GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        GL11.glPushAttrib(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_SCISSOR_BIT | GL11.GL_PIXEL_MODE_BIT);
        try {
            GL11.glReadBuffer(GL11.GL_BACK);
            GL11.glColorMask(true, true, true, true);
            GL11.glEnable(GL11.GL_SCISSOR_TEST);
            GL11.glScissor(x, y, 2, 2);
            return holds(x, y, 1, 0) && holds(x, y, 0, 1);
        } finally {
            GL11.glPopAttrib();
            if (pack != 0) GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pack);
            if (fb != 0) EXTFramebufferObject.glBindFramebufferEXT(EXTFramebufferObject.GL_FRAMEBUFFER_EXT, fb);
        }
    }

    private static final java.nio.ByteBuffer PIXEL = org.lwjgl.BufferUtils.createByteBuffer(16);

    private static boolean holds(int x, int y, int red, int green) {
        GL11.glClearColor(red, green, 0, 1);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        PIXEL.clear();
        GL11.glReadPixels(x, y, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, PIXEL);
        return (PIXEL.get(0) & 255) == red * 255 && (PIXEL.get(1) & 255) == green * 255;
    }

    /** True while frames shouldn't touch the window (see {@link #frameStart()}). */
    public static boolean inTransition() { return quiet || System.currentTimeMillis() < quietUntil; }
}
