package com.sunclient.util;

import com.sunclient.SunClient;
import com.sunclient.config.ClientSettings;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.EntityRenderer;
import org.lwjgl.opengl.Display;

/**
 * Full-resolution rendering on Retina Macs. LWJGL 2's high-DPI mode gives the window a framebuffer at the
 * screen's real pixel size but keeps reporting the window size and mouse in points. Minecraft 1.8.9 sizes
 * everything from those numbers, so it would draw into the bottom-left quarter. The Retina mixins convert
 * the few places that read them to pixels with {@link #px(int)}.
 */
public final class Retina {
    private static boolean enabled;

    private Retina() {}

    public static boolean enabled() { return enabled; }

    /**
     * Whether the drawable should be 2x right now. With "Menus only" too: in a world only the world itself is drawn at
     * 1x (WorldResolution), so menus, the HUD, lyrics and Skybeat are sharp. It is never switched for a menu.
     */
    public static boolean wanted() {
        if (!enabled) return false;
        if (!ClientSettings.get().lowResWorld) return true;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        return mc.theWorld == null || WorldResolution.possible();       // a shader pack draws its own way: all of it at 1x
    }

    /** "Menus only" in a world: the window is 2x and the world is drawn at half that. */
    public static boolean halfWorld() {
        return enabled && ClientSettings.get().lowResWorld && scale() > 1.5f && net.minecraft.client.Minecraft.getMinecraft().theWorld != null
                && WorldResolution.possible();
    }

    /** A Sun Client menu (Right Shift orbit, Solar Mods, settings, HUD editor...), not a vanilla or inventory screen. */
    public static boolean sunMenu(GuiScreen screen) {
        return screen != null && screen.getClass().getName().startsWith("com.sunclient.gui.")
                && !(screen instanceof net.minecraft.client.gui.inventory.GuiContainer);
    }

    /** Drawable pixels per window point, measured from the real drawable (0 = not measured yet). */
    private static volatile float measured;

    /** Called with the drawable's real pixel width (see MacFullscreen.frameStart). */
    public static void measured(int drawablePixels, int windowPoints) {
        if (drawablePixels > 0 && windowPoints > 0) measured = drawablePixels / (float) windowPoints;
    }

    /** The current pixels-per-point of the game's drawable. */
    public static float scale() {
        if (measured > 0) return measured;
        return enabled ? Display.getPixelScaleFactor() : 1f;
    }

    /** Points → pixels, using the drawable's real scale (1 when it is a plain 1x drawable). */
    public static int px(int points) {
        float s = scale();
        return s == 1f ? points : Math.round(points * s);
    }

    /** Windows High resolution: the display's scale (1.25 at 125 %) once the game is DPI aware, else 1. */
    private static float winScale = 1f;

    private static boolean winAware;

    public static float windowsScale() { return winScale; }

    /** Windows: whether High resolution is active this session. */
    public static boolean windowsAware() { return winAware; }

    /** Called just before the game window is created. */
    public static void beforeCreate() {
        if (OS.isWindows()) {
            // Windows stretches a DPI-unaware game's picture on 125 / 150 % displays (blurry). Aware, it renders at
            // the real pixel size; LWJGL then reports pixels everywhere, so no mouse or size conversion is needed.
            if (ClientSettings.get().retina && WinNative.ok()) {
                int mode = WinNative.dpiAware();
                winAware = mode > 0;
                if (mode > 0) winScale = Math.max(1f, WinNative.displayScale() / 100f);
                SunClient.LOG.info("High resolution: DPI aware mode {}, display scale {}", mode, winScale);
            }
            return;
        }
        if (!MacFullscreen.isMac() || !ClientSettings.get().retina) return;
        boolean hooks;
        try {
            hooks = RetinaAware.class.isAssignableFrom(GuiScreen.class) && RetinaAware.class.isAssignableFrom(EntityRenderer.class);
        } catch (Throwable t) {
            hooks = false;
        }
        if (!hooks) {
            SunClient.LOG.warn("Retina mode skipped: the mouse fixes didn't load (another mod loaded those classes first)");
            return;
        }
        System.setProperty("org.lwjgl.opengl.Display.enableHighDPI", "true");
        enabled = true;
    }
}
