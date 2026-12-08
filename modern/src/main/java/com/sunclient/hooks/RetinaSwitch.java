package com.sunclient.hooks;

import com.sunclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFWNativeCocoa;
import org.lwjgl.system.JNI;
import org.lwjgl.system.macosx.ObjCRuntime;

/**
 * macOS Retina modes. Off: the window surface is 1x. Full: 2x. Menus only: 2x on the title screen, lobby and
 * Sun Client menus, and 1x while you play, so in-game FPS is the same as with Retina off. The switch sets the
 * view's wantsBestResolutionOpenGLSurface (macOS scales a 1x surface up for free) and resizes the game to match.
 */
public final class RetinaSwitch {
    private RetinaSwitch() {}

    /** Solar Settings → Retina resolution, the line under the title. */
    public static final String DESCRIPTION = "Menus only: sharp menus, game at 1x (same FPS as Off). Full costs FPS.";

    public interface Duck { void sun$refresh(); }

    private static Boolean applied;

    public static boolean mac() { return System.getProperty("os.name", "").startsWith("Mac"); }

    public static boolean inWorld() { return Minecraft.getInstance().level != null; }

    /** Should the game render at 1x right now? */
    public static boolean oneX() {
        if (!mac()) return false;
        ClientSettings s = ClientSettings.get();
        // Menus only: 2x on the title screen, 1x once a world is loaded, menus included (switching while a menu
        // opened resized the game and its GUI scale under the menu)
        return !s.retina || (s.lowResWorld && inWorld() && !sunMenu());
    }

    /** A Sun Client menu is open (Right Shift orbit, Solar Mods, settings, HUD editor...): those stay sharp in a world too. */
    static boolean sunMenu() {
        Object sc = Minecraft.getInstance().screen;
        return sc != null && sc.getClass().getName().startsWith("com.sunclient.ui.");
    }

    public static void tick(Minecraft mc) {
        if (!mac() || mc.getWindow() == null) return;
        boolean one = oneX();
        if (applied != null && applied == one) return;
        applied = one;
        surface(mc.getWindow().handle(), !one);
        ((Duck) (Object) mc.getWindow()).sun$refresh();
        mc.resizeDisplay();
        com.sunclient.SunClient.LOG.info("Retina: game at {} ({}x{})", one ? "1x" : "2x", mc.getWindow().getWidth(), mc.getWindow().getHeight());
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
