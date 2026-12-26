package com.sunclient.util;

import com.sunclient.module.mods.Performance;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import net.minecraft.client.renderer.OpenGlHelper;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * Chunks and the sky are buffers of quads. Apple's OpenGL runs on Metal, which has no quads, so every quad draw was
 * turned into triangles by the driver on each call. One shared index buffer (0 1 2, 2 3 0 per quad) lets the same
 * buffers be drawn as indexed triangles directly: same vertices, same winding, same picture.
 */
public final class QuadIndex {
    private QuadIndex() {}

    private static final int ELEMENTS = 0x8893;   // GL_ELEMENT_ARRAY_BUFFER (same value for the ARB version)
    private static int ibo, quads;
    private static long checkAt;
    private static boolean allowed;

    private static boolean on() {
        long now = System.currentTimeMillis();
        if (now - checkAt > 500) {
            checkAt = now;
            Performance p = Performance.INSTANCE;
            allowed = p != null && p.isEnabled() && p.quadTriangles.get() && !ItemModelCache.optiFineShaders()
                    && !Boolean.getBoolean("sun.noquadindex");
        }
        return allowed;
    }

    /** glDrawArrays of quads (from a vertex buffer or client arrays): true = drawn here as triangles. */
    public static boolean draw(int mode, int first, int count) {
        if (mode != GL11.GL_QUADS || first != 0 || count < 4 || !OpenGlHelper.vboSupported || !on()) return false;
        int n = count >> 2;
        if (n > quads && !grow(n)) return false;
        OpenGlHelper.glBindBuffer(ELEMENTS, ibo);
        GL11.glDrawElements(GL11.GL_TRIANGLES, n * 6, GL11.GL_UNSIGNED_INT, 0L);
        OpenGlHelper.glBindBuffer(ELEMENTS, 0);
        return true;
    }

    private static boolean grow(int need) {
        int n = Math.max(need, Math.max(quads * 2, 16384));
        if (n > 4_000_000) return false;
        ByteBuffer bytes = BufferUtils.createByteBuffer(n * 6 * 4);
        IntBuffer b = bytes.asIntBuffer();
        for (int q = 0, v = 0; q < n; q++, v += 4) b.put(v).put(v + 1).put(v + 2).put(v + 2).put(v + 3).put(v);
        if (ibo == 0) ibo = OpenGlHelper.glGenBuffers();
        OpenGlHelper.glBindBuffer(ELEMENTS, ibo);
        OpenGlHelper.glBufferData(ELEMENTS, bytes, 0x88E4);   // GL_STATIC_DRAW
        OpenGlHelper.glBindBuffer(ELEMENTS, 0);
        quads = n;
        return true;
    }
}
