package com.vortexclient.util;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;

/**
 * Puts OpenGL back into a known state before HUD drawing.
 *
 * GlStateManager remembers the last colour it set and skips the GL call when asked for the same colour
 * again. Anything that calls glColor directly (OptiFine, other mods, coloured scoreboard/tab text on
 * servers) leaves the real colour different from the remembered one, so "set white" did nothing and HUD
 * elements came out tinted (often dark blue) and see-through. {@link #white()} forgets the cached value
 * first so white is really applied.
 */
public final class HudState {
    private HudState() {}

    public static void white() {
        GlStateManager.resetColor();
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    /** White colour, normal alpha blending, textures on, no lighting or fog. */
    public static void clean() {
        white();
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);  // keeps the HUD cache's alpha correct
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(516, 0.1f);
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
    }
}
