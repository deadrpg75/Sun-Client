package com.sunclient.hooks;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.JNI;
import org.lwjgl.system.macosx.ObjCRuntime;

/**
 * macOS Retina modes on 26.x (SDL3 + OpenGL). The window is always made high pixel density when Retina is on
 * (WindowMixin); at 1x the view's wantsBestResolutionOpenGLSurface is turned off and the framebuffer size is held to
 * the window size. Off: 1x. Full: 2x. Menus only: 2x too, but the world is drawn
 * at 1x and scaled up under the sharp HUD and menus.
 */
public final class RetinaSwitch {
    private RetinaSwitch() {}

    /** Solar Settings → Retina resolution, the line under the title. */
    public static final String DESCRIPTION = "Menus only: sharp menus, HUD and lyrics, world at 1x. Off is fastest.";

    public interface Duck { void sun$refresh(); }

    private static Boolean applied;

    public static boolean mac() { return System.getProperty("os.name", "").startsWith("Mac"); }

    /** The window was made at 2x (Retina on when the game started). */
    public static boolean hiDpiWindow;

    /** Should the game render at 1x right now? */
    public static boolean oneX() {
        if (!mac() || !hiDpiWindow) return mac();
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
        Minecraft mc = Minecraft.getInstance();
        if (!mac() || !s.retina || !s.lowResWorld || mc == null || mc.level == null || oneX()) return false;
        com.mojang.blaze3d.platform.Window win = mc.getWindow();
        return win != null && win.getWidth() > win.getScreenWidth() * 1.5f;          // not on a plain 1x screen
    }

    /** The GUI has the size it would have at 1x, with twice the pixels (WindowMixin). */
    private static boolean halved;

    public static void tick(Minecraft mc) {
        if (!mac() || !hiDpiWindow || mc.getWindow() == null) return;
        boolean one = oneX(), half = halfWorld();
        if (applied != null && applied == one) {
            if (half != halved) { halved = half; mc.resizeGui(); }              // the GUI scale is counted differently
            return;
        }
        halved = half;
        applied = one;
        surface(mc.getWindow().handle(), !one);
        ((Duck) (Object) mc.getWindow()).sun$refresh();
        mc.framebufferSizeChanged();
        com.sunclient.SunClient.LOG.info("Retina: game at {} ({}x{})", one ? "1x" : "2x", mc.getWindow().getWidth(), mc.getWindow().getHeight());
    }

    /** Sets the SDL window's GL surface to 2x (best resolution) or 1x, on the render (main) thread. */
    public static void surface(long sdlWindow, boolean best) {
        try {
            long fn = ObjCRuntime.getLibrary().getFunctionAddress("objc_msgSend");
            long win = SDLProperties.SDL_GetPointerProperty(SDLVideo.SDL_GetWindowProperties(sdlWindow), SDLVideo.SDL_PROP_WINDOW_COCOA_WINDOW_POINTER, 0L);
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

    /** The window's size in points (the 1x framebuffer size). */
    public static int[] points(long sdlWindow) {
        int[] w = new int[1], h = new int[1];
        try (org.lwjgl.system.MemoryStack st = org.lwjgl.system.MemoryStack.stackPush()) {
            java.nio.IntBuffer a = st.mallocInt(1), b = st.mallocInt(1);
            if (SDLVideo.SDL_GetWindowSize(sdlWindow, a, b)) { w[0] = a.get(0); h[0] = b.get(0); }
        }
        return new int[]{w[0], h[0]};
    }
}
