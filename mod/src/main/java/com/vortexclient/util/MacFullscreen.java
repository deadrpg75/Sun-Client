package com.vortexclient.util;

import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.vortexclient.VortexClient;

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
            if (isMac() && MacNative.ok()) { available = true; return true; }   // Vortex's own helper (works natively too)
            try {
                if (!isMac()) throw new IllegalStateException("not macOS");
                objc = NativeLibrary.getInstance("objc");
                msgSend = objc.getFunction("objc_msgSend");
                available = true;     // the window may not exist yet at startup; set() waits for it
            } catch (Throwable t) {
                VortexClient.LOG.warn("Native macOS fullscreen unavailable: {}", t.toString());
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
    private static long switchDeadline, lastSizeChange;

    private static void beginSwitch(boolean target) {
        long now = System.currentTimeMillis();
        switchTarget = target;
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
    private static boolean drawable2x;
    private static int measuredFor;

    public static void frameStart() {
        if (!available()) { quiet = false; return; }
        if (frames < 1000) frames++;
        if (pending != null && frames >= 30 && hasWindow()) set(pending);
        // make the drawable 2x (Retina on) or 1x (off) once the window is up, then keep measuring it so the
        // game is always sized to the drawable it really has (see Retina.scale and MixinMinecraft)
        // Retina "Menus only": 2x while no world is loaded (title screen, server list, settings), 1x in a world,
        // because presenting a 2x surface every frame costs ~2.5 ms on Apple GPUs (624 -> 228 FPS)
        boolean want = Retina.wanted();
        boolean switched = false;
        if (frames == 5 || frames == 60 || (frames > 60 && want != drawable2x && !inTransition())) {
            if (MacNative.refreshDrawable(want)) {
                drawable2x = want;
                switched = true;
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
        }
        if (switchTarget != null) {
            boolean done = lastFullscreen != null && lastFullscreen.booleanValue() == switchTarget.booleanValue()
                    && (w != switchFromW || h != switchFromH) && now - lastSizeChange >= 400;
            if (done || now > switchDeadline) switchTarget = null;
            else quietUntil = Math.max(quietUntil, now + 50);
        }
        lastW = w;
        lastH = h;
        quiet = now < quietUntil;
    }

    /** True while frames shouldn't touch the window (see {@link #frameStart()}). */
    public static boolean inTransition() { return quiet || System.currentTimeMillis() < quietUntil; }
}
