package com.sunclient.util;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import org.lwjgl.opengl.GL11;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Geometry that never changes, kept in a GPU vertex buffer and drawn with one call. On Apple's OpenGL a display
 * list made from Tessellator vertices replays far slower than the same vertices drawn from a buffer.
 */
public final class GpuMesh {
    public final int vbo, count, mode;
    public final VertexFormat format;

    private GpuMesh(int vbo, int count, int mode, VertexFormat format) {
        this.vbo = vbo; this.count = count; this.mode = mode; this.format = format;
    }

    /** Takes what a finished (finishDrawing) WorldRenderer holds; null when buffers aren't available or the format isn't. */
    public static GpuMesh of(WorldRenderer wr) {
        VertexFormat f = wr.getVertexFormat();
        int n = wr.getVertexCount();
        if (!OpenGlHelper.useVbo() || n == 0 || !supported(f)) return null;
        ByteBuffer data = wr.getByteBuffer().duplicate();
        data.position(0).limit(n * f.getNextOffset());
        int vbo = OpenGlHelper.glGenBuffers();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, vbo);
        OpenGlHelper.glBufferData(OpenGlHelper.GL_ARRAY_BUFFER, data, OpenGlHelper.GL_STATIC_DRAW);
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        return new GpuMesh(vbo, n, wr.getDrawMode(), f);
    }

    public static boolean supported(VertexFormat f) {
        for (VertexFormatElement el : f.getElements()) {
            switch (el.getUsage()) {
                case POSITION: case COLOR: case NORMAL: case PADDING: break;
                case UV: if (el.getIndex() != 0) return false; break;
                default: return false;
            }
        }
        return true;
    }

    public void delete() { OpenGlHelper.glDeleteBuffers(vbo); }

    public void draw() {
        int stride = format.getNextOffset();
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, vbo);
        List<VertexFormatElement> els = format.getElements();
        boolean colour = false;
        for (int i = 0; i < els.size(); i++) {
            VertexFormatElement el = els.get(i);
            long off = format.getOffset(i);
            int type = el.getType().getGlConstant(), size = el.getElementCount();
            switch (el.getUsage()) {
                case POSITION: GL11.glVertexPointer(size, type, stride, off); GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY); break;
                case COLOR: GL11.glColorPointer(size, type, stride, off); GL11.glEnableClientState(GL11.GL_COLOR_ARRAY); colour = true; break;
                case NORMAL: GL11.glNormalPointer(type, stride, off); GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY); break;
                case UV:
                    OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
                    GL11.glTexCoordPointer(size, type, stride, off);
                    GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
                    break;
                default: break;
            }
        }
        GL11.glDrawArrays(mode, 0, count);
        for (VertexFormatElement el : els) {
            switch (el.getUsage()) {
                case POSITION: GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY); break;
                case COLOR: GL11.glDisableClientState(GL11.GL_COLOR_ARRAY); break;
                case NORMAL: GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY); break;
                case UV: OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit); GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY); break;
                default: break;
            }
        }
        OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        if (colour) GlStateManager.resetColor();             // what the vanilla uploader does after a colour array
    }
}
