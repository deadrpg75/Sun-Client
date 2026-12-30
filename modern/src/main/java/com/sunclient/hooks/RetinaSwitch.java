package com.sunclient.hooks;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeCocoa;
import org.lwjgl.opengl.CGL;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.macosx.ObjCRuntime;

/**
 * macOS Retina modes. Off: the window surface is 1x. Full: 2x. Menus only: 2x too, but the world is drawn at 1x and
 * scaled up under the sharp HUD and menus. The switch sets the view's wantsBestResolutionOpenGLSurface (macOS scales a
 * 1x surface up for free) and resizes the game to match.
 */
public final class RetinaSwitch {
    private RetinaSwitch() {}

    /** Solar Settings → Retina resolution, the line under the title. */
    public static final String DESCRIPTION = "Menus only: sharp menus, HUD and lyrics, world at 1x. Off is fastest.";

    public interface Duck { void sun$refresh(); void sun$fullscreen(boolean on); }

    /** Another renderer (Vulkan) draws the game: there is no OpenGL context, so no GL call may be made. */
    public static final boolean VULKAN = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("vulkanmod");

    private static Boolean applied;

    public static boolean mac() { return System.getProperty("os.name", "").startsWith("Mac"); }

    public static boolean inWorld() { return Minecraft.getInstance().level != null; }

    /** Should the game render at 1x right now? */
    public static boolean oneX() {
        if (!mac()) return false;
        if (forced != null) return !forced;                    // the size the window's surface really has
        ClientSettings s = ClientSettings.get();
        return !s.retina;
    }

    /**
     * "Menus only" in a world: the window stays 2x, so menus, the HUD, lyrics and Skybeat are sharp, and only the world is
     * drawn at half that size (WorldScale). The window's surface is never switched: every switch made macOS build a new one,
     * and after a few the window showed a corner or went black.
     */
    public static boolean halfWorld() {
        ClientSettings s = ClientSettings.get();
        if (!mac() || !s.retina || !s.lowResWorld || !inWorld() || oneX()) return false;
        com.mojang.blaze3d.platform.Window win = Minecraft.getInstance().getWindow();
        return win != null && win.getWidth() > win.getScreenWidth() * 1.5f;          // not on a plain 1x screen
    }

    /** The GUI has the size it would have at 1x, with twice the pixels (WindowMixin). */
    private static boolean halved;

    public static void tick(Minecraft mc) {
        if (!mac() || mc.getWindow() == null || MacFullscreen.switching()) return;
        check(mc);
        boolean one = oneX(), half = halfWorld();
        if (applied != null && applied == one) {
            if (half != halved) { halved = half; mc.resizeDisplay(); }           // the GUI scale is counted differently
            return;
        }
        halved = half;
        applied = one;
        wrong = 0;
        since = 0;
        doubt = false;
        surface(mc.getWindow().handle(), !one);
        ((Duck) (Object) mc.getWindow()).sun$refresh();
        mc.resizeDisplay();
        com.sunclient.SunClient.LOG.info("Retina: game at {} ({}x{})", one ? "1x" : "2x", mc.getWindow().getWidth(), mc.getWindow().getHeight());
    }

    // ------------------------------------------------------------------ does the window really have that size?

    /**
     * Some Macs give the window a surface of the other size when it goes fullscreen, whatever AppKit reports: the game
     * draws at 2x and only its bottom-left quarter shows (or it sits small in that corner). So after every change of size
     * the back buffer itself is asked, a few times, as macOS can change it a little later. The surface can also keep the
     * size the window had before fullscreen: then only a corner of the game shows, blown up over the screen.
     */
    private static final int[] CHECKS = {2, 6, 12, 24, 50, 100, 200, 400};
    private static int since = Integer.MAX_VALUE / 2, wrong;
    private static long seen;
    private static boolean doubt;
    /** The surface stayed like this whatever was tried (true = 2x): the game follows it until the window changes. */
    private static Boolean forced;
    /** The surface stayed smaller than the game: the size it really has, which the game then draws at. */
    private static int[] held;
    /** The surface's size was set by hand (macOS didn't follow the window); undone when the window changes. */
    private static boolean fixed;
    /** Tests: 1 = the surface is broken once and can be repaired, 2 = it stays broken, 3 / 4 = the same, but too small, 5 = too big once (like after leaving fullscreen). */
    private static final int TEST = Integer.getInteger("sun.test.surface", 0);

    private static void check(Minecraft mc) {
        if (VULKAN) return;
        com.mojang.blaze3d.platform.Window win = mc.getWindow();
        int[] w = new int[1], h = new int[1];
        GLFW.glfwGetWindowSize(win.handle(), w, h);
        long now = ((long) w[0] << 32 | h[0]) * 31 + GLFW.glfwGetWindowMonitor(win.handle());
        if (now != seen) {
            seen = now;
            since = 0;
            wrong = 0;
            doubt = false;
            if (fixed) { fixed = false; backing(0, 0); }
            if (held != null) { held = null; applied = null; return; }
            if (forced != null) { forced = null; applied = null; return; }      // another window size: try the wanted one again
        }
        if (since > CHECKS[CHECKS.length - 1]) return;
        since++;
        boolean due = false;
        for (int c : CHECKS) due |= c == since;
        if (!due || applied == null || win.isMinimized() || w[0] < 64 || h[0] < 64) return;
        if (TEST > 0 && forced == null && (since == CHECKS[0] && wrong == 0 || TEST == 2 || TEST == 4)) {
            if (TEST == 5) { if (wrong == 0) backing(win.getWidth() * 3 / 2, win.getHeight() * 3 / 2); }
            else if (TEST < 3) surface(win.handle(), applied);
            else if (held == null) backing(w[0] * 3 / 5, h[0] / 2);
        }
        int fw = win.getWidth(), fh = win.getHeight();
        boolean big = fw > w[0] * 1.3f, small, ok;
        try {
            // the game's far corner must exist, and at 1x there must be nothing beyond it
            small = !drawsAt(fw - 4, fh - 4);
            // nothing beyond it either, at 2x too: leaving fullscreen can keep the fullscreen-sized surface, and the game
            // then sits in its bottom-left part with the old picture around it
            ok = !small && !drawsAt(fw + fw / 4, fh + fh / 4);
        } catch (RuntimeException e) { return; }
        if (TEST > 0) com.sunclient.SunClient.LOG.info("Surface check: game {}x{}, window {}x{}, ok {}", fw, fh, w[0], h[0], ok);
        if (ok) doubt = false;
        if (ok || held != null || (forced != null && !small)) return;
        // the new surface can take a few frames to arrive: only a second look that agrees counts
        if (!doubt) { doubt = true; return; }
        doubt = false;
        if (++wrong <= 3) {
            com.sunclient.SunClient.LOG.warn("The window's surface isn't the {} the game draws at ({}x{}, window {}x{}): making it again", big ? "2x" : "1x", fw, fh, w[0], h[0]);
            if (wrong == 1) surface(win.handle(), !big);            // setting the same value again does nothing
            surface(win.handle(), big);
            if (wrong == 2) reattach(win.handle());
            if (wrong == 3) { fixed = true; backing(fw, fh); }
            since = 0;
            return;
        }
        if (small && !big) {
            held = new int[]{reach(fw, true), reach(fh, false)};
            if (held[0] < 64 || held[1] < 64) { held = null; since = Integer.MAX_VALUE / 2; return; }
            com.sunclient.SunClient.LOG.warn("The window's surface stays {}x{}: the game draws at that size", held[0], held[1]);
            applied = null;
            return;
        }
        com.sunclient.SunClient.LOG.warn("The window's surface stays {}: the game uses that size", big ? "1x" : "2x");
        forced = !big;
        applied = null;
    }

    /** The most the framebuffer may be wide / high, given the window's size in points (WindowMixin). */
    public static int limit(int points, boolean width) { return held == null ? points : Math.min(points, held[width ? 0 : 1]); }

    /** How far the back buffer goes in one direction. */
    private static int reach(int max, boolean across) {
        int lo = 0, hi = max;
        while (hi - lo > 1) {
            int m = (lo + hi) / 2;
            if (across ? drawsAt(m - 1, 2) : drawsAt(2, m - 1)) lo = m; else hi = m;
        }
        return lo;
    }

    /** Sets the size of the GL surface itself instead of leaving it to the window; 0 = the window's again. */
    private static void backing(int w, int h) {
        if (VULKAN) return;
        long ctx = CGL.CGLGetCurrentContext();
        if (ctx == 0) return;
        if (w > 0) CGL.CGLSetParameter(ctx, 304, new int[]{w, h});          // kCGLCPSurfaceBackingSize
        if (w > 0) CGL.CGLEnable(ctx, 305); else CGL.CGLDisable(ctx, 305);     // kCGLCESurfaceBackingSize
        CGL.CGLUpdateContext(ctx);
    }

    /** Whether the window's back buffer has a pixel at (x, y): writes two colours there and reads them back. */
    private static boolean drawsAt(int x, int y) {
        int fb = GL30C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), rfb = GL30C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING);
        int pack = GL30C.glGetInteger(GL30C.GL_PIXEL_PACK_BUFFER_BINDING);
        boolean scissor = GL30C.glIsEnabled(GL30C.GL_SCISSOR_TEST);
        try (MemoryStack st = MemoryStack.stackPush()) {
            java.nio.IntBuffer box = st.mallocInt(4);
            java.nio.FloatBuffer clear = st.mallocFloat(4);
            java.nio.ByteBuffer mask = st.malloc(4);
            GL30C.glGetIntegerv(GL30C.GL_SCISSOR_BOX, box);
            GL30C.glGetFloatv(GL30C.GL_COLOR_CLEAR_VALUE, clear);
            GL30C.glGetBooleanv(GL30C.GL_COLOR_WRITEMASK, mask);
            GL30C.glBindFramebuffer(GL30C.GL_FRAMEBUFFER, 0);
            if (pack != 0) GL30C.glBindBuffer(GL30C.GL_PIXEL_PACK_BUFFER, 0);
            GL30C.glColorMask(true, true, true, true);
            GL30C.glEnable(GL30C.GL_SCISSOR_TEST);
            GL30C.glScissor(x, y, 2, 2);
            try {
                return holds(st, x, y, 1, 0) && holds(st, x, y, 0, 1);
            } finally {
                GL30C.glScissor(box.get(0), box.get(1), box.get(2), box.get(3));
                if (!scissor) GL30C.glDisable(GL30C.GL_SCISSOR_TEST);
                GL30C.glClearColor(clear.get(0), clear.get(1), clear.get(2), clear.get(3));
                GL30C.glColorMask(mask.get(0) != 0, mask.get(1) != 0, mask.get(2) != 0, mask.get(3) != 0);
                if (pack != 0) GL30C.glBindBuffer(GL30C.GL_PIXEL_PACK_BUFFER, pack);
                GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, fb);
                GL30C.glBindFramebuffer(GL30C.GL_READ_FRAMEBUFFER, rfb);
            }
        }
    }

    private static boolean holds(MemoryStack st, int x, int y, int red, int green) {
        java.nio.ByteBuffer px = st.calloc(4);
        GL30C.glClearColor(red, green, 0, 1);
        GL30C.glClear(GL30C.GL_COLOR_BUFFER_BIT);
        GL30C.glReadPixels(x, y, 1, 1, GL30C.GL_RGBA, GL30C.GL_UNSIGNED_BYTE, px);
        return (px.get(0) & 255) == red * 255 && (px.get(1) & 255) == green * 255;
    }

    /** Takes the GL context off the view and puts it back, which makes macOS allocate a new surface. */
    private static void reattach(long handle) {
        try {
            long fn = ObjCRuntime.getLibrary().getFunctionAddress("objc_msgSend");
            long win = GLFWNativeCocoa.glfwGetCocoaWindow(handle);
            long view = win == 0 ? 0 : JNI.invokePPP(win, ObjCRuntime.sel_getUid("contentView"), fn);
            long ctx = JNI.invokePPP(ObjCRuntime.objc_getClass("NSOpenGLContext"), ObjCRuntime.sel_getUid("currentContext"), fn);
            if (view == 0 || ctx == 0) return;
            JNI.invokePPPV(ctx, ObjCRuntime.sel_getUid("setView:"), 0L, fn);
            JNI.invokePPPV(ctx, ObjCRuntime.sel_getUid("setView:"), view, fn);
            JNI.invokePPV(ctx, ObjCRuntime.sel_getUid("update"), fn);
        } catch (Throwable t) {
            com.sunclient.SunClient.LOG.warn("Couldn't make a new surface: {}", t.toString());
        }
    }

    /** Sets the window's GL surface to 2x (best resolution) or 1x, on the main thread (the render thread on macOS). */
    public static void surface(long handle, boolean best) {
        try {
            long fn = ObjCRuntime.getLibrary().getFunctionAddress("objc_msgSend");
            long win = GLFWNativeCocoa.glfwGetCocoaWindow(handle);
            if (win == 0 || fn == 0) return;
            long view = JNI.invokePPP(win, ObjCRuntime.sel_getUid("contentView"), fn);
            if (view == 0) return;
            JNI.invokePPPV(view, ObjCRuntime.sel_getUid("setWantsBestResolutionOpenGLSurface:"), best ? 1L : 0L, fn);
            long ctx = JNI.invokePPP(ObjCRuntime.objc_getClass("NSOpenGLContext"), ObjCRuntime.sel_getUid("currentContext"), fn);
            if (ctx != 0) JNI.invokePPV(ctx, ObjCRuntime.sel_getUid("update"), fn);
        } catch (Throwable t) {
            com.sunclient.SunClient.LOG.warn("Couldn't switch the Retina surface: {}", t.toString());
        }
    }
}
