package com.sunclient.hooks;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlBuffer;
import com.sunclient.mixin.render.GlBufferAccess;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;

import java.nio.ByteBuffer;

/**
 * A vertex buffer that is filled again for every picture (minimaps) must not be written while the GPU still reads the
 * last one: the driver then waits for the whole frame, which was 40% of the time on a Mac. The first piece gets new
 * memory (the driver keeps the old one until the GPU is done), the pieces after it are written without waiting: nobody
 * has read that part of the new memory yet. Only for OpenGL without persistent buffers, as on macOS.
 */
public final class FreshBuffer {
    private FreshBuffer() {}

    private static GpuBufferSlice slice;
    private static Boolean works;

    private static boolean works() {
        if (works == null) {
            try {
                var c = GL.getCapabilities();
                works = c.OpenGL31 && !c.OpenGL44 && !c.GL_ARB_buffer_storage;
            } catch (IllegalStateException e) { works = false; }
        }
        return works;
    }

    /** The next piece to write; a piece at 0 means everything written before has been drawn. */
    public static void piece(GpuBufferSlice s) {
        slice = null;
        if (!(s.buffer() instanceof GlBuffer b) || b.isClosed() || !works()) return;
        if (s.offset() == 0) {
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, ((GlBufferAccess) b).sun$handle());
            GL15.glBufferData(GL31.GL_COPY_WRITE_BUFFER, b.size(), GL15.GL_STREAM_DRAW);
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
        }
        slice = s;
    }

    /** True = written. */
    public static boolean write(GpuBufferSlice s, ByteBuffer data) {
        if (slice == null || s != slice) return false;
        slice = null;
        int n = data.remaining();
        if (n == 0 || n > s.length()) return false;
        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, ((GlBufferAccess) s.buffer()).sun$handle());
        try {
            ByteBuffer to = GL30.glMapBufferRange(GL31.GL_COPY_WRITE_BUFFER, s.offset(), n, GL30.GL_MAP_WRITE_BIT | GL30.GL_MAP_UNSYNCHRONIZED_BIT | GL30.GL_MAP_INVALIDATE_RANGE_BIT);
            if (to == null) return false;
            to.put(data.duplicate());
            return GL15.glUnmapBuffer(GL31.GL_COPY_WRITE_BUFFER);
        } finally {
            GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
        }
    }
}
