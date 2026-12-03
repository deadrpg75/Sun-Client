package com.vortexclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.EXTFramebufferObject;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.nio.ByteBuffer;

/** Draws a HUD element into an off-screen layer, then shows the layer see-through (the Opacity setting). */
public final class HudLayer {
    private HudLayer() {}

    private static int fbo = -1, tex = -1, depth = -1, w, h;
    private static boolean broken;

    public static void draw(float alpha, Runnable element) {
        Minecraft mc = Minecraft.getMinecraft();
        if (alpha >= 0.995f || broken || !OpenGlHelper.framebufferSupported) { element.run(); return; }
        int previous = GL11.glGetInteger(EXTFramebufferObject.GL_FRAMEBUFFER_BINDING_EXT);
        if ((fbo < 0 || w != mc.displayWidth || h != mc.displayHeight) && !create(mc.displayWidth, mc.displayHeight, previous)) { element.run(); return; }
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
        GlStateManager.clearColor(0, 0, 0, 0);
        GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        HudState.clean();
        element.run();
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);

        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.disableAlpha();
        GlStateManager.disableLighting();
        GlStateManager.resetColor();
        GlStateManager.color(alpha, alpha, alpha, alpha);      // the layer is premultiplied
        GlStateManager.bindTexture(tex);
        ScaledResolution sr = new ScaledResolution(mc);
        double sw = sr.getScaledWidth_double(), sh = sr.getScaledHeight_double();
        Tessellator t = Tessellator.getInstance();
        WorldRenderer wr = t.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(0, sh, 0).tex(0, 0).endVertex();
        wr.pos(sw, sh, 0).tex(1, 0).endVertex();
        wr.pos(sw, 0, 0).tex(1, 1).endVertex();
        wr.pos(0, 0, 0).tex(0, 1).endVertex();
        t.draw();
        GlStateManager.enableAlpha();
        HudState.clean();
    }

    private static boolean create(int width, int height, int previous) {
        if (fbo >= 0) { OpenGlHelper.glDeleteFramebuffers(fbo); GlStateManager.deleteTexture(tex); OpenGlHelper.glDeleteRenderbuffers(depth); }
        w = width;
        h = height;
        fbo = OpenGlHelper.glGenFramebuffers();
        tex = GL11.glGenTextures();
        depth = OpenGlHelper.glGenRenderbuffers();
        GlStateManager.bindTexture(tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
        OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
        OpenGlHelper.glBindRenderbuffer(OpenGlHelper.GL_RENDERBUFFER, depth);
        OpenGlHelper.glRenderbufferStorage(OpenGlHelper.GL_RENDERBUFFER, GL14.GL_DEPTH_COMPONENT24, w, h);
        OpenGlHelper.glFramebufferRenderbuffer(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_DEPTH_ATTACHMENT, OpenGlHelper.GL_RENDERBUFFER, depth);
        broken = OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER) != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE;
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
        return !broken;
    }
}
