package com.sunclient.hooks;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFWNativeCocoa;
import org.lwjgl.system.JNI;
import org.lwjgl.system.macosx.ObjCRuntime;

/**
 * Fullscreen on a Mac is macOS's own fullscreen (the green button's). GLFW's changes the display mode instead, and its
 * list has no scaled Retina sizes: on a 1470x956 screen it picks 1920x1200, the screen stays as it was, and only the
 * bottom-left part of the game is visible.
 */
public final class MacFullscreen {
    private MacFullscreen() {}

    public static final boolean ON = System.getProperty("os.name", "").startsWith("Mac");
    private static final boolean HIDDEN = Boolean.getBoolean("sun.hidden");
    /** How long macOS animates; the window isn't drawn meanwhile (drawing into a surface being resized crashed Apple's GL). */
    private static final long SWITCH = 1_200_000_000L;

    private static int frames, tries;
    private static boolean last, asked;
    private static long until, next;

    public static boolean switching() { return until != 0 && System.nanoTime() < until; }

    /** Every frame, before the picture goes to the window: false = don't draw to it now. */
    public static boolean frame(Minecraft mc) {
        if (!ON || HIDDEN) return true;
        Window win = mc.getWindow();
        long now = System.nanoTime();
        frames++;
        boolean is = is(win.handle());
        if (is != last) {
            last = is;
            until = now + SWITCH;
            if (!asked) follow(mc, is);                          // the green button, or a swipe
        }
        if (now < until) return false;
        if (until != 0) {                                        // macOS is done: the surface follows the window's new size
            until = 0;
            RetinaSwitch.surface(win.handle(), !RetinaSwitch.oneX());
        }
        if (win.isFullscreen() == is) { asked = false; tries = 0; return true; }
        if (frames < 30 || now < next) return true;              // macOS ignores it before the window is on screen
        if (tries++ >= 3) { tries = 0; asked = false; follow(mc, is); return true; }
        asked = true;
        next = now + 2 * SWITCH;
        until = now + SWITCH;
        toggle(win.handle());
        com.sunclient.SunClient.LOG.info("Fullscreen: {}", is ? "leaving" : "entering");
        return false;
    }

    /** The game's own switch and its option say what the window really is. */
    private static void follow(Minecraft mc, boolean on) {
        ((RetinaSwitch.Duck) (Object) mc.getWindow()).sun$fullscreen(on);
        mc.options.fullscreen().set(on);
        mc.options.save();
    }

    private static long send() { return ObjCRuntime.getLibrary().getFunctionAddress("objc_msgSend"); }

    private static boolean is(long handle) {
        long w = GLFWNativeCocoa.glfwGetCocoaWindow(handle);
        return w != 0 && (JNI.invokePPP(w, ObjCRuntime.sel_getUid("styleMask"), send()) & 1L << 14) != 0;      // NSWindowStyleMaskFullScreen
    }

    private static void toggle(long handle) {
        long w = GLFWNativeCocoa.glfwGetCocoaWindow(handle);
        if (w != 0) JNI.invokePPPV(w, ObjCRuntime.sel_getUid("toggleFullScreen:"), 0L, send());
    }
}
