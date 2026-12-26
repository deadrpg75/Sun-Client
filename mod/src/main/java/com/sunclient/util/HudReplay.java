package com.sunclient.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.VertexFormat;
import net.minecraft.client.renderer.vertex.VertexFormatElement;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Recorded HUD elements (Minecraft's scoreboard and chat). Every frame they redo the same work: sort the scores,
 * format and measure every line, and draw each rectangle and string on its own. Here the element is really drawn
 * at the HUD refresh rate (and whenever chat changes); its rectangles and text quads are recorded with the GL state
 * they were drawn with, and the other frames replay them as a couple of draws. Nothing is drawn off screen, so
 * there are no framebuffer switches (each costs a full store / load of the screen on Apple's GPUs).
 *
 * Pieces drawn with the same state are joined into one draw; a piece only moves ahead of others that don't overlap
 * it on screen, so the picture is the same. Anything the recorder doesn't understand (other primitives or vertex
 * formats) draws as usual and switches recording off for that element.
 */
public final class HudReplay {
    public static final HudReplay SCOREBOARD = new HudReplay("scoreboard"), CHAT = new HudReplay("chat");

    /** The element being recorded right now. */
    public static HudReplay recording;

    private static final int STRIDE = 9;                       // x y z u v r g b a (eye space)
    private static final FloatBuffer MV = BufferUtils.createFloatBuffer(16), COLOR = BufferUtils.createFloatBuffer(16);
    private static final java.nio.IntBuffer INT = BufferUtils.createIntBuffer(16);
    private static FloatBuffer upload = BufferUtils.createFloatBuffer(STRIDE * 4 * 256);

    private final String name;
    private final List<Group> groups = new ArrayList<Group>();
    private boolean valid, dirty, broken;
    private long lastNanos;
    private int w, h, scale;
    private final int[] end = new int[State.SIZE];
    private final float[] endColor = new float[4];

    private HudReplay(String name) { this.name = name; }

    /** Draw again on the next frame (chat changed). */
    public void invalidate() { dirty = true; }

    /** Scoreboard / chat recording: Solar Flare on with HUD caching, in a world with no menu open. */
    public static boolean on() {
        com.sunclient.module.mods.Performance p = com.sunclient.module.mods.Performance.INSTANCE;
        Minecraft mc = Minecraft.getMinecraft();
        return p != null && p.isEnabled() && p.hudCache.on() && p.replayHud.get() && mc.currentScreen == null
                && !Boolean.getBoolean("sun.noreplay") && !ItemModelCache.optiFineBlocks();
    }

    /** Draws the element: recorded at the HUD refresh rate, replayed in between. */
    public void draw(Runnable original) {
        if (broken || recording != null || !on()) { original.run(); return; }
        Minecraft mc = Minecraft.getMinecraft();
        com.sunclient.module.mods.Performance p = com.sunclient.module.mods.Performance.INSTANCE;
        int rate = p == null ? 60 : p.hudRefresh.getInt();
        long now = System.nanoTime(), period = 1_000_000_000L / Math.max(1, rate);
        if (mc.displayWidth != w || mc.displayHeight != h || mc.gameSettings.guiScale != scale) {
            w = mc.displayWidth; h = mc.displayHeight; scale = mc.gameSettings.guiScale;
            valid = false;
        }
        if (!valid || dirty || now / period != lastNanos / period) {
            lastNanos = now;
            dirty = false;
            groups.clear();
            recording = this;
            try { original.run(); } finally { recording = null; }
            if (broken) return;                                // gave up part way: what was recorded is already drawn
            State.read(end);
            COLOR.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, COLOR);
            COLOR.get(endColor, 0, 4);
            valid = true;
        }
        replay();
    }

    // ------------------------------------------------------------------ recording

    /** Tessellator.draw() while recording: true = recorded (don't draw). */
    public static boolean tessellator(WorldRenderer wr) {
        HudReplay r = recording;
        if (r == null) return false;
        VertexFormat f = wr.getVertexFormat();
        int mode = wr.getDrawMode(), n = wr.getVertexCount();
        if (mode != GL11.GL_QUADS || !readable(f)) { r.giveUp("draw mode " + mode + " / " + f); return false; }
        wr.finishDrawing();
        if (n == 0) { wr.reset(); return true; }
        float[] v = new float[n * STRIDE];
        ByteBuffer b = wr.getByteBuffer();
        int stride = f.getNextOffset(), pos = -1, col = -1, uv = -1;
        List<VertexFormatElement> els = f.getElements();
        for (int i = 0; i < els.size(); i++) {
            switch (els.get(i).getUsage()) {
                case POSITION: pos = f.getOffset(i); break;
                case COLOR: col = f.getOffset(i); break;
                case UV: if (els.get(i).getIndex() == 0) uv = f.getOffset(i); break;
                default: break;
            }
        }
        COLOR.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, COLOR);
        float cr = COLOR.get(0), cg = COLOR.get(1), cb = COLOR.get(2), ca = COLOR.get(3);
        for (int i = 0; i < n; i++) {
            int o = i * stride, k = i * STRIDE;
            v[k] = b.getFloat(o + pos); v[k + 1] = b.getFloat(o + pos + 4); v[k + 2] = b.getFloat(o + pos + 8);
            if (uv >= 0) { v[k + 3] = b.getFloat(o + uv); v[k + 4] = b.getFloat(o + uv + 4); }
            if (col >= 0) {
                v[k + 5] = (b.get(o + col) & 0xFF) / 255f; v[k + 6] = (b.get(o + col + 1) & 0xFF) / 255f;
                v[k + 7] = (b.get(o + col + 2) & 0xFF) / 255f; v[k + 8] = (b.get(o + col + 3) & 0xFF) / 255f;
            } else { v[k + 5] = cr; v[k + 6] = cg; v[k + 7] = cb; v[k + 8] = ca; }
        }
        wr.reset();
        r.add(v, n * STRIDE);
        return true;
    }

    /** FontBatch's collected characters (x y z u v r g b a) while recording: true = recorded. */
    public static boolean font(FloatBuffer buf, int verts) {
        HudReplay r = recording;
        if (r == null) return false;
        float[] v = new float[verts * STRIDE];
        FloatBuffer d = buf.duplicate();
        d.position(0).limit(verts * STRIDE);
        d.get(v);
        r.add(v, v.length);
        return true;
    }

    /** Something drawn while recording that the recorder can't take: draw what it has now and stop recording this element. */
    public static void unknown(String what) {
        if (recording != null) recording.giveUp(what);
    }

    private void giveUp(String why) {
        broken = true;
        recording = null;
        com.sunclient.SunClient.LOG.info("HUD recording off for the {}: {}", name, why);
        if (!groups.isEmpty()) {
            int[] now = new int[State.SIZE];
            State.read(now);
            float[] c = new float[4];
            COLOR.clear();
            GL11.glGetFloat(GL11.GL_CURRENT_COLOR, COLOR);
            COLOR.get(c, 0, 4);
            drawGroups();
            State.apply(now, c);
            groups.clear();
        }
    }

    private static boolean readable(VertexFormat f) {
        boolean pos = false;
        for (VertexFormatElement el : f.getElements()) {
            switch (el.getUsage()) {
                case POSITION: if (el.getType() != VertexFormatElement.EnumType.FLOAT || el.getElementCount() != 3) return false; pos = true; break;
                case COLOR: if (el.getType() != VertexFormatElement.EnumType.UBYTE || el.getElementCount() != 4) return false; break;
                case UV:
                    if (el.getIndex() != 0) return false;
                    if (el.getType() != VertexFormatElement.EnumType.FLOAT || el.getElementCount() != 2) return false;
                    break;
                case NORMAL: case PADDING: break;
                default: return false;
            }
        }
        return pos;
    }

    private void add(float[] v, int len) {
        // into eye space (the GUI matrix of this moment), so replays don't depend on the matrices
        MV.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MV);
        float m0 = MV.get(0), m1 = MV.get(1), m2 = MV.get(2), m4 = MV.get(4), m5 = MV.get(5), m6 = MV.get(6),
                m8 = MV.get(8), m9 = MV.get(9), m10 = MV.get(10), m12 = MV.get(12), m13 = MV.get(13), m14 = MV.get(14);
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int k = 0; k < len; k += STRIDE) {
            float x = v[k], y = v[k + 1], z = v[k + 2];
            float ex = m0 * x + m4 * y + m8 * z + m12, ey = m1 * x + m5 * y + m9 * z + m13;
            v[k] = ex; v[k + 1] = ey; v[k + 2] = m2 * x + m6 * y + m10 * z + m14;
            if (ex < x0) x0 = ex; if (ex > x1) x1 = ex; if (ey < y0) y0 = ey; if (ey > y1) y1 = ey;
        }
        int[] st = new int[State.SIZE];
        State.read(st);
        // join the last group with the same state, unless something drawn after it overlaps this piece
        Group target = null;
        for (int i = groups.size() - 1; i >= 0; i--) {
            Group g = groups.get(i);
            if (Arrays.equals(g.state, st)) { target = g; break; }
            if (g.overlaps(x0, y0, x1, y1)) break;
        }
        if (target == null) { target = new Group(st); groups.add(target); }
        target.add(v, len, x0, y0, x1, y1);
    }

    // ------------------------------------------------------------------ replay

    private void replay() {
        drawGroups();
        State.apply(end, endColor);
    }

    private void drawGroups() {
        if (OpenGlHelper.useVbo()) OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        for (Group g : groups) {
            State.apply(g.state, null);
            if (upload.capacity() < g.len) upload = BufferUtils.createFloatBuffer(Math.max(g.len, upload.capacity() * 2));
            upload.clear();
            upload.put(g.data, 0, g.len);
            int count = g.len / STRIDE;
            FloatBuffer p = upload.duplicate(), t = upload.duplicate(), c = upload.duplicate();
            p.limit(g.len).position(0);
            t.limit(g.len).position(3);
            c.limit(g.len).position(5);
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
        }
        GlStateManager.popMatrix();
    }

    private static final class Group {
        final int[] state;
        float[] data = new float[STRIDE * 16];
        int len;
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        // each piece's own box, so pieces that only share a group's bounds don't count as overlapping
        float[] boxes = new float[16];
        int nBoxes;

        Group(int[] state) { this.state = state; }

        void add(float[] v, int n, float ax, float ay, float bx, float by) {
            if (len + n > data.length) data = Arrays.copyOf(data, Math.max(len + n, data.length * 2));
            System.arraycopy(v, 0, data, len, n);
            len += n;
            if (nBoxes * 4 + 4 > boxes.length) boxes = Arrays.copyOf(boxes, boxes.length * 2);
            boxes[nBoxes * 4] = ax; boxes[nBoxes * 4 + 1] = ay; boxes[nBoxes * 4 + 2] = bx; boxes[nBoxes * 4 + 3] = by;
            nBoxes++;
            x0 = Math.min(x0, ax); y0 = Math.min(y0, ay); x1 = Math.max(x1, bx); y1 = Math.max(y1, by);
        }

        boolean overlaps(float ax, float ay, float bx, float by) {
            if (ax >= x1 || bx <= x0 || ay >= y1 || by <= y0) return false;
            for (int i = 0; i < nBoxes; i++) {
                int o = i * 4;
                if (ax < boxes[o + 2] && bx > boxes[o] && ay < boxes[o + 3] && by > boxes[o + 1]) return true;
            }
            return false;
        }
    }

    /** The GL state a piece is drawn with: texture on + which, blending + function, alpha test, depth test. */
    private static final class State {
        static final int SIZE = 9;

        static void read(int[] s) {
            s[0] = GL11.glIsEnabled(GL11.GL_TEXTURE_2D) ? 1 : 0;
            INT.clear();
            GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D, INT);
            s[1] = INT.get(0);
            s[2] = GL11.glIsEnabled(GL11.GL_BLEND) ? 1 : 0;
            s[3] = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
            s[4] = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            s[5] = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
            s[6] = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            s[7] = GL11.glIsEnabled(GL11.GL_ALPHA_TEST) ? 1 : 0;
            s[8] = GL11.glIsEnabled(GL11.GL_DEPTH_TEST) ? 1 : 0;
        }

        static void apply(int[] s, float[] color) {
            if (s[0] != 0) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
            GlStateManager.bindTexture(s[1]);
            if (s[2] != 0) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
            GlStateManager.tryBlendFuncSeparate(s[3], s[4], s[5], s[6]);
            if (s[7] != 0) GlStateManager.enableAlpha(); else GlStateManager.disableAlpha();
            if (s[8] != 0) GlStateManager.enableDepth(); else GlStateManager.disableDepth();
            if (color != null) {
                GlStateManager.resetColor();                    // a colour array leaves the current colour undefined
                GlStateManager.color(color[0], color[1], color[2], color[3]);
            }
        }
    }
}
