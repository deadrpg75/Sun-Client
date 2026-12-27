package com.sunclient.util;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;

/**
 * Text batching. Minecraft's font draws every character with its own glBegin / glEnd, so a 30-character chat line
 * or a name tag is a few dozen separate draws. While one string is drawn, the character quads (whatever positions
 * and texture coordinates the font computes, OptiFine's HD fonts included) are collected with their colour and
 * drawn with one call when the string ends, the texture changes, or an underline / strikethrough is drawn.
 */
public final class FontBatch {
    private FontBatch() {}

    private static final int STRIDE = 9;                       // x y z u v r g b a
    private static FloatBuffer buf = BufferUtils.createFloatBuffer(STRIDE * 4 * 512);
    private static int verts;
    private static boolean active;
    private static ResourceLocation texture;
    private static float r = 1, g = 1, b = 1, a = 1;

    // the current glBegin ... glEnd
    private static int mode = -1, n;
    private static float u, v;
    private static final float[] q = new float[STRIDE * 4];

    private static long checkAt;
    private static boolean allowed;

    /** Text is being collected right now (renderStringAtPos runs with batching on). */
    public static boolean enabled() { return on(); }

    private static boolean on() {
        long now = System.currentTimeMillis();
        if (now - checkAt > 500) {
            checkAt = now;
            com.sunclient.module.mods.Performance p = com.sunclient.module.mods.Performance.INSTANCE;
            allowed = (p == null || p.batchText.get()) && !ItemModelCache.optiFineBlocks() && !Boolean.getBoolean("sun.nofontbatch");
        }
        return allowed;
    }

    /** renderStringAtPos HEAD. */
    public static void start() {
        if (active) flush();
        active = on();
        texture = null;
    }

    /** renderStringAtPos RETURN. */
    public static void stop() {
        if (!active) return;
        flush();
        active = false;
    }

    public static void color(float r, float g, float b, float a) {
        FontBatch.r = r; FontBatch.g = g; FontBatch.b = b; FontBatch.a = a;
        GlStateManager.color(r, g, b, a);
    }

    /** The font sets this colour itself: letters collected from now on carry it. */
    public static void note(float r, float g, float b, float a) { FontBatch.r = r; FontBatch.g = g; FontBatch.b = b; FontBatch.a = a; }

    /** The font binds its page texture before every character: a different page draws what was collected first. */
    public static void bind(ResourceLocation location) {
        if (active && verts > 0 && texture != null && !texture.equals(location)) flush();
        texture = location;
    }

    public static void glBegin(int m) {
        if (!active) { HudReplay.unknown("text drawn one character at a time"); GL11.glBegin(m); return; }
        mode = m;
        n = 0;
    }

    public static void glTexCoord2f(float s, float t) {
        if (mode < 0) { GL11.glTexCoord2f(s, t); return; }
        u = s; v = t;
    }

    public static void glVertex3f(float x, float y, float z) {
        if (mode < 0) { GL11.glVertex3f(x, y, z); return; }
        if (n < 4) {
            int o = n * STRIDE;
            q[o] = x; q[o + 1] = y; q[o + 2] = z; q[o + 3] = u; q[o + 4] = v;
            q[o + 5] = r; q[o + 6] = g; q[o + 7] = b; q[o + 8] = a;
        }
        n++;
    }

    public static void glEnd() {
        if (mode < 0) { GL11.glEnd(); return; }
        int m = mode;
        mode = -1;
        if (n != 4 || (m != GL11.GL_TRIANGLE_STRIP && m != GL11.GL_QUADS)) {   // not a character quad: draw it as it was
            flush();
            HudReplay.unknown("text primitive " + m);
            GL11.glBegin(m);
            for (int i = 0; i < Math.min(n, 4); i++) {
                int o = i * STRIDE;
                GL11.glTexCoord2f(q[o + 3], q[o + 4]);
                GL11.glVertex3f(q[o], q[o + 1], q[o + 2]);
            }
            GL11.glEnd();
            return;
        }
        ensure(4);
        buf.position(verts * STRIDE);
        if (m == GL11.GL_QUADS) buf.put(q, 0, STRIDE * 4);
        else {                                                  // strip 0 1 2 3 = quad 0 1 3 2
            buf.put(q, 0, STRIDE * 2);
            buf.put(q, STRIDE * 3, STRIDE);
            buf.put(q, STRIDE * 2, STRIDE);
        }
        verts += 4;
    }

    private static void ensure(int more) {
        if ((verts + more) * STRIDE <= buf.capacity()) return;
        FloatBuffer bigger = BufferUtils.createFloatBuffer(Math.max(buf.capacity() * 2, (verts + more) * STRIDE));
        buf.position(0).limit(verts * STRIDE);
        bigger.put(buf);
        buf = bigger;
        buf.limit(buf.capacity());
    }

    /** Draws what was collected (before an underline / strikethrough, a new texture page, or at the end of the string). */
    public static void flush() {
        if (verts == 0) return;
        int count = verts;
        verts = 0;
        if (NameTagBatch.font(buf, count, texture)) { buf.limit(buf.capacity()); return; }
        if (HudReplay.font(buf, count)) { buf.limit(buf.capacity()); return; }
        if (OpenGlHelper.useVbo()) OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        FloatBuffer p = buf.duplicate(), t = buf.duplicate(), c = buf.duplicate();
        p.limit(count * STRIDE).position(0);
        t.limit(count * STRIDE).position(3);
        c.limit(count * STRIDE).position(5);
        GL11.glVertexPointer(3, STRIDE * 4, p);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glTexCoordPointer(2, STRIDE * 4, t);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glColorPointer(4, STRIDE * 4, c);
        GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glDrawArrays(GL11.GL_QUADS, 0, count);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
        GL11.glColor4f(r, g, b, a);                             // a colour array leaves the current colour undefined
        buf.limit(buf.capacity());
    }
}
