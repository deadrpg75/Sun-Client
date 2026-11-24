package com.vortexclient.util;

import com.vortexclient.VortexClient;
import com.vortexclient.config.ClientSettings;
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

    /** Points → pixels (identity when Retina mode is off). */
    public static int px(int points) {
        if (!enabled) return points;
        return Math.round(points * Display.getPixelScaleFactor());
    }

    /** Called just before the game window is created. */
    public static void beforeCreate() {
        if (!MacFullscreen.isMac() || !ClientSettings.get().retina) return;
        boolean hooks;
        try {
            hooks = RetinaAware.class.isAssignableFrom(GuiScreen.class) && RetinaAware.class.isAssignableFrom(EntityRenderer.class);
        } catch (Throwable t) {
            hooks = false;
        }
        if (!hooks) {
            VortexClient.LOG.warn("Retina mode skipped: the mouse fixes didn't load (another mod loaded those classes first)");
            return;
        }
        System.setProperty("org.lwjgl.opengl.Display.enableHighDPI", "true");
        enabled = true;
    }
}
