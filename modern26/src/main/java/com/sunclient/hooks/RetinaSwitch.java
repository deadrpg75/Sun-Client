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
 * the window size. Off: 1x. Full: 2x. Menus only: 2x on the title screen and while a Sun Client menu is open
 * (Right Shift), 1x while you play, so in-game FPS is the same as with Retina off.
 */
public final class RetinaSwitch {
    private RetinaSwitch() {}

    /** Solar Settings → Retina resolution, the line under the title. */
    public static final String DESCRIPTION = "Menus only: sharp menus, game at 1x (same FPS as Off). Full costs FPS.";

    public interface Duck { void sun$refresh(); }

    private static Boolean applied;

    public static boolean mac() { return System.getProperty("os.name", "").startsWith("Mac"); }

    /** The window was made at 2x (Retina on when the game started). */
    public static boolean hiDpiWindow;

    /** Should the game render at 1x right now? */
    public static boolean oneX() {
        if (!mac() || !hiDpiWindow) return mac();
        ClientSettings s = ClientSettings.get();
        if (!s.retina) return true;
        Minecraft mc = Minecraft.getInstance();
        // Menus only: 1x while you play; Sun Client's own menus stay sharp in a world too
        if (mc == null || mc.gui == null) return false;            // called while the window is made, before Gui exists
        Object sc = mc.gui.screen();
        boolean sun = sc != null && sc.getClass().getName().startsWith("com.sunclient.ui.");
        return s.lowResWorld && mc.level != null && !sun;
    }

    public static void tick(Minecraft mc) {
        if (!mac() || !hiDpiWindow || mc.getWindow() == null) return;
        boolean one = oneX();
        if (applied != null && applied == one) return;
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
