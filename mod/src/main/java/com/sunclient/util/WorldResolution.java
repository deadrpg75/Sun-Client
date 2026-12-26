package com.sunclient.util;

import com.sunclient.module.mods.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Solar Flare → World resolution: on a GPU that can't keep up with the window's pixels (built-in graphics on a big
 * screen), the world is drawn into a smaller buffer and stretched to the window; the HUD and menus are drawn after
 * that at full size, so text stays sharp. 100% = off (the usual way, nothing extra).
 *
 * While the world is drawn, a viewport of the window's size becomes the small buffer's size, and binding the main
 * framebuffer binds the small one (OptiFine draws the world with its own code, so both hooks are global).
 */
public final class WorldResolution {
    private WorldResolution() {}

    private static final int TEST = Integer.getInteger("sun.worldres", 0);   // test hook: percent
    private static int fbo, tex, depth, w, h;
    private static boolean active, broken, said;

    /** The size the world is drawn at right now (0 = not scaled). */
    public static boolean active() { return active; }

    private static float scale(Minecraft mc) {
        Performance p = Performance.INSTANCE;
        if (p == null || !p.isEnabled() || broken || !OpenGlHelper.framebufferSupported) return 1f;
        int v = TEST > 0 ? TEST : p.worldResolution.getInt();
        if (v >= 100 || ItemModelCache.optiFineShaders() || mc.gameSettings.anaglyph) return 1f;
        return Math.max(25, v) / 100f;
    }

    /** Before EntityRenderer.renderWorld. */
    public static void begin() {
        Minecraft mc = Minecraft.getMinecraft();
        float s = scale(mc);
        if (!said) { said = true; com.sunclient.SunClient.LOG.info("World resolution: {}%", Math.round(s * 100)); }
        if (s >= 1f) return;
        int tw = Math.max(16, Math.round(mc.displayWidth * s)), th = Math.max(16, Math.round(mc.displayHeight * s));
        if (!ensure(tw, th)) return;
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
        active = true;
        GL11.glViewport(0, 0, w, h);
    }

    /** GlStateManager.viewport while the world is drawn: the window's size becomes the buffer's. */
    public static boolean viewport(int x, int y, int vw, int vh) {
        if (!active) return false;
        Minecraft mc = Minecraft.getMinecraft();
        if (x != 0 || y != 0 || vw != mc.displayWidth || vh != mc.displayHeight) return false;
        GL11.glViewport(0, 0, w, h);
        return true;
    }

    /** Framebuffer.bindFramebuffer of the main framebuffer while the world is drawn: true = bound ours instead. */
    public static boolean bindMain(net.minecraft.client.shader.Framebuffer f, boolean viewport) {
        if (!active || f != Minecraft.getMinecraft().getFramebuffer()) return false;
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
        if (viewport) GL11.glViewport(0, 0, w, h);
        return true;
    }

    /** After EntityRenderer.renderWorld: the small picture is stretched over the window. */
    public static void end() {
        if (!active) return;
        active = false;
        Minecraft mc = Minecraft.getMinecraft();
        if (OpenGlHelper.isFramebufferEnabled()) mc.getFramebuffer().bindFramebuffer(true);
        else { OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, 0); GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight); }

        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0, 1, 0, 1, -1, 1);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.disableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        GlStateManager.colorMask(true, true, true, false);
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.enableTexture2D();
        GlStateManager.bindTexture(tex);
        GL11.glBegin(GL11.GL_QUADS);
        GL11.glTexCoord2f(0, 0); GL11.glVertex2f(0, 0);
        GL11.glTexCoord2f(1, 0); GL11.glVertex2f(1, 0);
        GL11.glTexCoord2f(1, 1); GL11.glVertex2f(1, 1);
        GL11.glTexCoord2f(0, 1); GL11.glVertex2f(0, 1);
        GL11.glEnd();
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        GlStateManager.enableAlpha();
        GlStateManager.enableCull();
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
    }

    private static boolean ensure(int tw, int th) {
        if (fbo != 0 && tw == w && th == h) return true;
        try {
            if (fbo == 0) {
                fbo = OpenGlHelper.glGenFramebuffers();
                tex = GL11.glGenTextures();
                depth = OpenGlHelper.glGenRenderbuffers();
            }
            GlStateManager.bindTexture(tex);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, tw, th, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
            GlStateManager.bindTexture(0);
            OpenGlHelper.glBindRenderbuffer(OpenGlHelper.GL_RENDERBUFFER, depth);
            OpenGlHelper.glRenderbufferStorage(OpenGlHelper.GL_RENDERBUFFER, GL14.GL_DEPTH_COMPONENT24, tw, th);
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
            OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
            OpenGlHelper.glFramebufferRenderbuffer(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_DEPTH_ATTACHMENT, OpenGlHelper.GL_RENDERBUFFER, depth);
            int status = OpenGlHelper.glCheckFramebufferStatus(OpenGlHelper.GL_FRAMEBUFFER);
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, 0);
            if (status != OpenGlHelper.GL_FRAMEBUFFER_COMPLETE) {
                broken = true;
                com.sunclient.SunClient.LOG.warn("World resolution: framebuffer not complete ({}), drawing at full size", status);
                return false;
            }
            w = tw; h = th;
            return true;
        } catch (Throwable t) {
            broken = true;
            com.sunclient.SunClient.LOG.warn("World resolution unavailable: {}", t.toString());
            return false;
        }
    }
}
