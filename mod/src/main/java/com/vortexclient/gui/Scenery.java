package com.vortexclient.gui;

import com.vortexclient.config.ClientSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashSet;
import java.util.Set;

/**
 * The Cherry Grove photos (tools/panorama, 2560 x 1440), split by theme: Sunrise shows only the bright daytime
 * scenes, Sunset only golden hour, dusk and blue hour. Used full screen by the title screen and the emote wheel.
 */
public final class Scenery {
    private Scenery() {}

    private static final String[] SUNRISE = {"cherry_1", "cherry_2", "cherry_4"};
    private static final String[] SUNRISE_NAMES = {"Blossom morning", "Clear noon", "Misty dawn"};
    private static final String[] SUNSET = {"cherry_5", "cherry_6", "cherry_7"};
    private static final String[] SUNSET_NAMES = {"Golden hour", "Dusk", "Blue hour"};
    private static final Set<ResourceLocation> MIPMAPPED = new HashSet<ResourceLocation>();
    public static final float W = 2560, H = 1440;

    private static String[] set() { return Theme.LIGHT ? SUNRISE : SUNSET; }

    public static int count() { return set().length; }

    public static int index() { return Math.abs(ClientSettings.get().cherryView) % count(); }

    public static String name(int i) { return (Theme.LIGHT ? SUNRISE_NAMES : SUNSET_NAMES)[Math.abs(i) % count()]; }

    public static ResourceLocation photo() { return photo(index()); }

    public static ResourceLocation photo(int i) { return new ResourceLocation("vortex", "textures/gui/" + set()[Math.abs(i) % count()] + ".jpg"); }

    /** Next scene of the current theme. */
    public static void next() {
        ClientSettings s = ClientSettings.get();
        s.cherryView = (index() + 1) % count();
        s.save();
    }

    /** The current scene, cropped to fill (x, y, w, h); {@code focusY} 0..1 picks which part stays when cropping. */
    public static void draw(float x, float y, float w, float h, float focusY) {
        draw(photo(), W, H, x, y, w, h, focusY);
    }

    public static void draw(ResourceLocation tex, float pw, float ph, float x, float y, float w, float h, float focusY) {
        float u = 0, v = 0, uw = pw, vh = ph;
        if (w / h > pw / ph) { vh = pw * h / w; v = (ph - vh) * focusY; }
        else { uw = ph * w / h; u = (pw - uw) / 2f; }
        Minecraft.getMinecraft().getTextureManager().bindTexture(tex);
        boolean mips = mipmaps(tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, mips ? GL11.GL_LINEAR_MIPMAP_LINEAR : GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.enableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.color(1f, 1f, 1f, 1f);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + h, 0).tex(u / pw, (v + vh) / ph).endVertex();
        wr.pos(x + w, y + h, 0).tex((u + uw) / pw, (v + vh) / ph).endVertex();
        wr.pos(x + w, y, 0).tex((u + uw) / pw, v / ph).endVertex();
        wr.pos(x, y, 0).tex(u / pw, v / ph).endVertex();
        tess.draw();
        GlStateManager.enableBlend();
        GlStateManager.enableAlpha();
    }

    /** Builds mipmaps once (texture bound), so the big photo stays smooth when drawn smaller. */
    private static boolean mipmaps(ResourceLocation tex) {
        if (MIPMAPPED.contains(tex)) return true;
        try {
            if (!org.lwjgl.opengl.GLContext.getCapabilities().GL_EXT_framebuffer_object) return false;
            org.lwjgl.opengl.EXTFramebufferObject.glGenerateMipmapEXT(GL11.GL_TEXTURE_2D);
            MIPMAPPED.add(tex);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
