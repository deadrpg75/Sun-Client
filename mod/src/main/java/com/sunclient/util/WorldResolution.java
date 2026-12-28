package com.sunclient.util;

import com.sunclient.module.mods.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Retina "Menus only": the world at 1x under a 2x HUD, menus, lyrics and Skybeat player.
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
    private static int fbo, tex, depth, before, w, h;        // before = the world's depth as it was before the hand
    private static boolean active, broken, said;

    /** The size the world is drawn at right now (0 = not scaled). */
    public static boolean active() { return active; }

    private static float scale(Minecraft mc) {
        Performance p = Performance.INSTANCE;
        int v = TEST > 0 ? TEST : p == null || !p.isEnabled() ? 100 : p.worldResolution.getInt();
        boolean half = Retina.halfWorld();
        if (v >= 100 && !half || !possible()) return 1f;
        return Math.max(25, Math.min(100, v)) / (half ? 200f : 100f);
    }

    /** The world can be drawn smaller than the window on this computer, with these settings. */
    public static boolean possible() {
        return !broken && OpenGlHelper.framebufferSupported && !Minecraft.getMinecraft().gameSettings.anaglyph && !ItemModelCache.optiFineShaders();
    }

    // ------------------------------------------------------------------ text in the world, at the window's full size

    /** Lyrics and the Skybeat player: drawn once the world was stretched, against the small buffer's depth. */
    private static final class Late {
        final Runnable draw;
        final java.nio.FloatBuffer projection = org.lwjgl.BufferUtils.createFloatBuffer(16), view = org.lwjgl.BufferUtils.createFloatBuffer(16);
        Late(Runnable draw) { this.draw = draw; }
    }

    public static final int OPEN = 0, COVERED = 1, SKY = 2;

    private static final java.util.List<Late> LATE = new java.util.ArrayList<Late>();
    private static boolean kept, late, programBroken;
    private static int program, kindAt;

    /** Draws it later with today's matrices, at the window's size. False = the world isn't scaled, draw it now. */
    public static boolean later(Runnable draw) {
        if (!active || late || programBroken) return false;
        Late l = new Late(draw);
        GL11.glGetFloat(GL11.GL_PROJECTION_MATRIX, l.projection);
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, l.view);
        LATE.add(l);
        return true;
    }

    /** The world is drawn, the hand isn't yet: keeps the depth for what comes later. */
    public static void keep() {
        if (!active || LATE.isEmpty()) return;
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
        GlStateManager.bindTexture(before);
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);
        kept = true;
    }

    private static void drawLate() {
        if (!kept || LATE.isEmpty() || !program()) { LATE.clear(); return; }
        unit(2, before);
        unit(3, depth);
        late = true;
        try {
            for (Late l : LATE) {
                GlStateManager.matrixMode(GL11.GL_PROJECTION);
                GlStateManager.pushMatrix();
                GL11.glLoadMatrix(l.projection);
                GlStateManager.matrixMode(GL11.GL_MODELVIEW);
                GlStateManager.pushMatrix();
                GL11.glLoadMatrix(l.view);
                try { l.draw.run(); }
                finally {
                    GlStateManager.matrixMode(GL11.GL_PROJECTION);
                    GlStateManager.popMatrix();
                    GlStateManager.matrixMode(GL11.GL_MODELVIEW);
                    GlStateManager.popMatrix();
                }
            }
        } finally {
            late = false;
            LATE.clear();
            unit(2, 0);
            unit(3, 0);
            GlStateManager.disableFog();            // they leave the state of a world being drawn; the HUD comes next
            GlStateManager.disableBlend();
            GlStateManager.enableDepth();
        }
    }

    /** Units the game itself doesn't use, so its texture cache stays right. */
    private static void unit(int n, int texture) {
        org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0 + n);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
    }

    /** Around drawing one textured quad later: looks up what covers it. kind: OPEN, COVERED (behind blocks) or SKY. */
    public static void shade(int kind) {
        if (!late) return;
        GlStateManager.disableDepth();
        org.lwjgl.opengl.GL20.glUseProgram(program);
        org.lwjgl.opengl.GL20.glUniform1i(kindAt, kind);
    }

    public static void shaded() {
        if (!late) return;
        org.lwjgl.opengl.GL20.glUseProgram(0);
        GlStateManager.enableDepth();
    }

    private static final String VERT = "#version 120\nvarying vec4 place;\nvoid main() { gl_TexCoord[0] = gl_MultiTexCoord0; gl_FrontColor = gl_Color;"
            + " place = gl_ModelViewProjectionMatrix * gl_Vertex; gl_Position = place; }";
    private static final String FRAG = "#version 120\nuniform sampler2D tex, world, hand; uniform int kind; varying vec4 place;\n"
            + "void main() {\n"
            + "  vec2 at = place.xy / place.w * 0.5 + 0.5; float w = texture2D(world, at).r, here = gl_FragCoord.z;\n"
            + "  if (texture2D(hand, at).r < 1.0) discard;\n"                      // the hand and what it holds are in front
            + "  if (kind == 0 && here > w || kind == 1 && here <= w || kind == 2 && w < 1.0) discard;\n"
            + "  gl_FragColor = texture2D(tex, gl_TexCoord[0].xy) * gl_Color;\n}";

    private static boolean program() {
        if (program != 0) return true;
        try {
            int p = org.lwjgl.opengl.GL20.glCreateProgram();
            org.lwjgl.opengl.GL20.glAttachShader(p, shader(org.lwjgl.opengl.GL20.GL_VERTEX_SHADER, VERT));
            org.lwjgl.opengl.GL20.glAttachShader(p, shader(org.lwjgl.opengl.GL20.GL_FRAGMENT_SHADER, FRAG));
            org.lwjgl.opengl.GL20.glLinkProgram(p);
            if (org.lwjgl.opengl.GL20.glGetProgrami(p, org.lwjgl.opengl.GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(org.lwjgl.opengl.GL20.glGetProgramInfoLog(p, 1000));
            org.lwjgl.opengl.GL20.glUseProgram(p);
            org.lwjgl.opengl.GL20.glUniform1i(org.lwjgl.opengl.GL20.glGetUniformLocation(p, "tex"), 0);
            org.lwjgl.opengl.GL20.glUniform1i(org.lwjgl.opengl.GL20.glGetUniformLocation(p, "world"), 2);
            org.lwjgl.opengl.GL20.glUniform1i(org.lwjgl.opengl.GL20.glGetUniformLocation(p, "hand"), 3);
            org.lwjgl.opengl.GL20.glUseProgram(0);
            kindAt = org.lwjgl.opengl.GL20.glGetUniformLocation(p, "kind");
            program = p;
            return true;
        } catch (Throwable t) {
            programBroken = true;
            com.sunclient.SunClient.LOG.warn("Sharp text in a smaller world unavailable: {}", t.toString());
            return false;
        }
    }

    private static int shader(int type, String source) {
        int s = org.lwjgl.opengl.GL20.glCreateShader(type);
        org.lwjgl.opengl.GL20.glShaderSource(s, source);
        org.lwjgl.opengl.GL20.glCompileShader(s);
        if (org.lwjgl.opengl.GL20.glGetShaderi(s, org.lwjgl.opengl.GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(org.lwjgl.opengl.GL20.glGetShaderInfoLog(s, 1000));
        return s;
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
        kept = false;
        LATE.clear();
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
        drawLate();
    }

    private static int texture(int filter) {
        int id = GL11.glGenTextures();
        GlStateManager.bindTexture(id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        return id;
    }

    private static boolean ensure(int tw, int th) {
        if (fbo != 0 && tw == w && th == h) return true;
        try {
            if (fbo == 0) {
                fbo = OpenGlHelper.glGenFramebuffers();
                tex = texture(GL11.GL_LINEAR);
                depth = texture(GL11.GL_NEAREST);
                before = texture(GL11.GL_NEAREST);
            }
            GlStateManager.bindTexture(tex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, tw, th, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (java.nio.ByteBuffer) null);
            for (int d : new int[]{depth, before}) {
                GlStateManager.bindTexture(d);
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, tw, th, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, (java.nio.ByteBuffer) null);
            }
            GlStateManager.bindTexture(0);
            OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, fbo);
            OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
            OpenGlHelper.glFramebufferTexture2D(OpenGlHelper.GL_FRAMEBUFFER, OpenGlHelper.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);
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
