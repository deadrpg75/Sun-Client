package com.sunclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;

/**
 * HUD caching: the Sun HUD is drawn into an off-screen image at most N times a
 * second and that image is shown on the frames in between, so a 900 FPS frame doesn't redraw every
 * keystroke box and text line. Profiling put the HUD at ~8% of frame time on a busy server.
 *
 * Uses its own OpenGL framebuffer rather than Minecraft's Framebuffer class, which does nothing when the
 * game's "fboEnable" option is off or OptiFine's Fast Render is on (both are the fast settings).
 */
public final class HudCache {
    private static int fbo = -1, tex = -1, depth = -1, w, h;
    private static long lastNanos;
    private static boolean broken;
    /** How many times the HUD was really drawn (Bench splits frame times by it). */
    public static int redraws;
    private static int lastTick;
    private static boolean deferred;
    private static final boolean DEFER = !Boolean.getBoolean("sun.hud.nodefer");

    private HudCache() {}

    public static void render(ScaledResolution sr, int refreshRate, Runnable drawHud) {
        Minecraft mc = Minecraft.getMinecraft();
        if (broken || !OpenGlHelper.framebufferSupported) { drawHud.run(); return; }
        int dw = mc.displayWidth, dh = mc.displayHeight;
        boolean fresh = false;
        if (fbo < 0 || dw != w || dh != h) {
            if (!create(dw, dh)) { broken = true; drawHud.run(); return; }
            fresh = true;
        }
        int previous = GL11.glGetInteger(org.lwjgl.opengl.EXTFramebufferObject.GL_FRAMEBUFFER_BINDING_EXT);
        long now = System.nanoTime();
        // a frame that also ran a game tick is already the slowest kind; move a due redraw to the next frame
        int tick = mc.ingameGUI != null ? mc.ingameGUI.getUpdateCounter() : 0;
        boolean tickFrame = tick != lastTick;
        lastTick = tick;
        boolean due = fresh || refreshRate <= 0 || now - lastNanos >= 1_000_000_000L / refreshRate;
        if (DEFER && due && tickFrame && !fresh && refreshRate > 0 && !deferred) { deferred = true; due = false; }
        if (due) {
            deferred = false;
            lastNanos = now;
            redraws++;
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
            GlStateManager.viewport(0, 0, w, h);
            GlStateManager.clearColor(0f, 0f, 0f, 0f);
            GlStateManager.clear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
            HudState.clean();
            drawHud.run();
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
            GlStateManager.viewport(0, 0, dw, dh);
        }
        // the cached image is premultiplied by alpha, so composite with ONE / ONE_MINUS_SRC_ALPHA
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.enableTexture2D();
        GlStateManager.disableAlpha();
        // force a real white: the cached colour can be stale (see HudState), which tinted the HUD dark blue
        HudState.white();
        GlStateManager.bindTexture(tex);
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
        GlStateManager.disableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
    }

    private static boolean create(int width, int height) {
        delete();
        w = width;
        h = height;
        fbo = OpenGlHelper.glGenFramebuffers();
        tex = GL11.glGenTextures();
        depth = OpenGlHelper.glGenRenderbuffers();
        GlStateManager.bindTexture(tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        int previous = GL11.glGetInteger(org.lwjgl.opengl.EXTFramebufferObject.GL_FRAMEBUFFER_BINDING_EXT);
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
        OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
        OpenGlHelper.glBindRenderbuffer(OpenGlHelper.GL_RENDERBUFFER, depth);
        OpenGlHelper.glRenderbufferStorage(OpenGlHelper.GL_RENDERBUFFER, org.lwjgl.opengl.GL14.GL_DEPTH_COMPONENT24, w, h);
        OpenGlHelper.glFramebufferRenderbuffer(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_DEPTH_ATTACHMENT, OpenGlHelper.GL_RENDERBUFFER, depth);
        int status = OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER);
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, previous);
        if (status != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE) {
            com.sunclient.SunClient.LOG.warn("HUD caching off: framebuffer incomplete ({})", status);
            delete();
            return false;
        }
        return true;
    }

    private static void delete() {
        if (fbo >= 0) OpenGlHelper.glDeleteFramebuffers(fbo);
        if (tex >= 0) GlStateManager.deleteTexture(tex);
        if (depth >= 0) OpenGlHelper.glDeleteRenderbuffers(depth);
        fbo = tex = depth = -1;
    }
}
