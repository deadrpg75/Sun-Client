package com.sunclient.util;

import com.sunclient.mixin.mods.AccessorModelBox;
import com.sunclient.mixin.mods.AccessorTexturedQuad;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.model.PositionTextureVertex;
import net.minecraft.client.model.TexturedQuad;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.util.Vec3;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;

import java.nio.FloatBuffer;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Model batching. A player is ~12 model parts plus ~4 armour pieces with 2-5 parts each, and every part is its own
 * display list call with its own matrix pushes; on Apple's OpenGL (and most drivers) each such call costs more than
 * the geometry itself, so a crowd of players was mostly call overhead.
 *
 * While a whole model is drawn (an entity's main model, one armour piece, a glint pass), the parts don't call their
 * lists: each part's boxes are transformed on the CPU with the current GL matrix and the part's own offset, rotation
 * point and angles (exactly what ModelRenderer does in GL), into eye space, and the model is drawn with one
 * glDrawArrays at the end, under an identity modelview. Texture, colour, lighting, fog, lightmap, blending and the
 * texture matrix are the same state the parts would have been drawn with, so the picture is the same.
 *
 * Not batched: OptiFine shaders and emissive textures (extra passes / vertex attributes), and parts with OptiFine
 * custom entity model sprites or animations; those draw the vanilla way (the batch is flushed first, so the order
 * of drawing is kept).
 */
public final class ModelBatch {
    private ModelBatch() {}

    private static int depth;
    private static int verts;
    private static FloatBuffer out = BufferUtils.createFloatBuffer(8 * 4096);
    private static FloatBuffer outPos = out.duplicate(), outTex, outNormal;
    static { views(); }
    private static final FloatBuffer MV = BufferUtils.createFloatBuffer(16);
    private static final float[] base = new float[16];
    private static float[][] stack = new float[32][16];

    private static final class Geo { float scale; int cubes; float[] v; boolean vanilla; }
    private static final Map<ModelRenderer, Geo> GEO = new IdentityHashMap<ModelRenderer, Geo>();

    private static long checkAt;
    private static boolean allowed;

    public static boolean active() { return depth > 0; }

    private static boolean on() {
        long now = System.currentTimeMillis();
        if (now - checkAt > 500) {
            checkAt = now;
            com.sunclient.module.mods.Performance p = com.sunclient.module.mods.Performance.INSTANCE;
            allowed = (p == null || p.batchModels.get()) && !ItemModelCache.optiFineBlocks() && !Boolean.getBoolean("sun.nobatch");
        }
        return allowed;
    }

    /** Starts a batch (nested calls join the outer one). False = draw the usual way. */
    public static boolean begin() {
        if (depth == 0 && !on()) return false;
        depth++;
        return true;
    }

    public static void end() {
        if (--depth == 0) flush();
    }

    /** ModelRenderer.render(scale) while batching: true = added to the batch (skip the original). */
    public static boolean part(ModelRenderer r, float scale) {
        if (r.isHidden || !r.showModel) return true;      // vanilla draws nothing either
        if (!supported(r, scale)) { flush(); return false; }
        MV.clear();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MV);
        MV.get(base);
        emit(r, scale, base, 0);
        return true;
    }

    private static boolean supported(ModelRenderer r, float scale) {
        Geo g = geo(r, scale);
        if (g.vanilla) return false;
        if (r.childModels != null) for (ModelRenderer c : r.childModels) if (c != null && !supported(c, scale)) return false;
        return true;
    }

    private static void emit(ModelRenderer r, float scale, float[] parent, int level) {
        if (r.isHidden || !r.showModel) return;
        if (level >= stack.length) stack = java.util.Arrays.copyOf(stack, stack.length * 2);
        float[] m = stack[level];
        if (m == null) m = stack[level] = new float[16];
        System.arraycopy(parent, 0, m, 0, 16);
        translate(m, r.offsetX, r.offsetY, r.offsetZ);
        if (r.rotationPointX != 0 || r.rotationPointY != 0 || r.rotationPointZ != 0)
            translate(m, r.rotationPointX * scale, r.rotationPointY * scale, r.rotationPointZ * scale);
        if (r.rotateAngleZ != 0) rotate(m, r.rotateAngleZ, 2);
        if (r.rotateAngleY != 0) rotate(m, r.rotateAngleY, 1);
        if (r.rotateAngleX != 0) rotate(m, r.rotateAngleX, 0);
        add(geo(r, scale).v, m);
        if (r.childModels != null) for (ModelRenderer c : r.childModels) emit(c, scale, m, level + 1);
    }

    private static void add(float[] v, float[] m) {
        int n = v.length / 8;
        if (n == 0) return;
        if ((verts + n) * 8 > out.capacity()) {
            FloatBuffer bigger = BufferUtils.createFloatBuffer(Math.max(out.capacity() * 2, (verts + n) * 8));
            out.position(0).limit(verts * 8);
            bigger.put(out);
            out = bigger;
            views();
        }
        out.limit(out.capacity());
        out.position(verts * 8);
        for (int i = 0; i < v.length; i += 8) {
            float x = v[i], y = v[i + 1], z = v[i + 2], nx = v[i + 5], ny = v[i + 6], nz = v[i + 7];
            out.put(m[0] * x + m[4] * y + m[8] * z + m[12]);
            out.put(m[1] * x + m[5] * y + m[9] * z + m[13]);
            out.put(m[2] * x + m[6] * y + m[10] * z + m[14]);
            out.put(v[i + 3]).put(v[i + 4]);
            float ex = m[0] * nx + m[4] * ny + m[8] * nz, ey = m[1] * nx + m[5] * ny + m[9] * nz, ez = m[2] * nx + m[6] * ny + m[10] * nz;
            float len = (float) Math.sqrt(ex * ex + ey * ey + ez * ez);
            if (len > 1e-6f) { ex /= len; ey /= len; ez /= len; }
            out.put(ex).put(ey).put(ez);
        }
        verts += n;
    }

    private static void views() {
        outPos = out.duplicate();
        outTex = out.duplicate();
        outNormal = out.duplicate();
    }

    private static void flush() {
        if (verts == 0) return;
        int n = verts;
        verts = 0;
        if (OpenGlHelper.useVbo()) OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        outPos.limit(n * 8).position(0);
        outTex.limit(n * 8).position(3);
        outNormal.limit(n * 8).position(5);
        GL11.glVertexPointer(3, 32, outPos);
        GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
        OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
        GL11.glTexCoordPointer(2, 32, outTex);
        GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glNormalPointer(32, outNormal);
        GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
        if (!QuadIndex.draw(GL11.GL_QUADS, 0, n)) GL11.glDrawArrays(GL11.GL_QUADS, 0, n);
        GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
        GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
        GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
        GL11.glPopMatrix();
    }

    /** A part's boxes in its own space: x y z u v nx ny nz per vertex, built the way TexturedQuad.draw does. */
    private static Geo geo(ModelRenderer r, float scale) {
        Geo g = GEO.get(r);
        List<ModelBox> cubes = r.cubeList;
        int count = cubes == null ? 0 : cubes.size();
        if (g != null && g.scale == scale && g.cubes == count) return g;
        g = new Geo();
        g.scale = scale;
        g.cubes = count;
        g.vanilla = optiFineCustom(r);
        int quads = 0;
        if (count > 0) for (ModelBox b : cubes) quads += ((AccessorModelBox) b).sun$quads().length;
        float[] v = new float[quads * 4 * 8];
        int i = 0;
        if (count > 0) for (ModelBox b : cubes) {
            for (TexturedQuad q : ((AccessorModelBox) b).sun$quads()) {
                PositionTextureVertex[] p = q.vertexPositions;
                if (p.length != 4) { g.vanilla = true; continue; }
                Vec3 a = p[1].vector3D.subtractReverse(p[0].vector3D);
                Vec3 c = p[1].vector3D.subtractReverse(p[2].vector3D);
                Vec3 nrm = c.crossProduct(a).normalize();
                float nx = (float) nrm.xCoord, ny = (float) nrm.yCoord, nz = (float) nrm.zCoord;
                if (((AccessorTexturedQuad) q).sun$inverted()) { nx = -nx; ny = -ny; nz = -nz; }
                for (PositionTextureVertex pv : p) {
                    v[i++] = (float) pv.vector3D.xCoord * scale;
                    v[i++] = (float) pv.vector3D.yCoord * scale;
                    v[i++] = (float) pv.vector3D.zCoord * scale;
                    v[i++] = pv.texturePositionX;
                    v[i++] = pv.texturePositionY;
                    v[i++] = nx; v[i++] = ny; v[i++] = nz;
                }
            }
        }
        g.v = i == v.length ? v : java.util.Arrays.copyOf(v, i);
        GEO.put(r, g);
        return g;
    }

    private static java.lang.reflect.Field spriteList, modelUpdater;
    private static boolean looked;
    /** OptiFine custom entity models: sprite boxes or animations that only its own render code draws. */
    private static boolean optiFineCustom(ModelRenderer r) {
        try {
            if (!looked) {
                looked = true;
                try { spriteList = ModelRenderer.class.getDeclaredField("spriteList"); spriteList.setAccessible(true); } catch (NoSuchFieldException ignored) {}
                try { modelUpdater = ModelRenderer.class.getDeclaredField("modelUpdater"); modelUpdater.setAccessible(true); } catch (NoSuchFieldException ignored) {}
            }
            if (spriteList != null) { Object l = spriteList.get(r); if (l instanceof List && !((List<?>) l).isEmpty()) return true; }
            return modelUpdater != null && modelUpdater.get(r) != null;
        } catch (Throwable t) { return true; }
    }

    // column-major 4x4, like GL: m = m * T
    private static void translate(float[] m, float x, float y, float z) {
        if (x == 0 && y == 0 && z == 0) return;
        m[12] += m[0] * x + m[4] * y + m[8] * z;
        m[13] += m[1] * x + m[5] * y + m[9] * z;
        m[14] += m[2] * x + m[6] * y + m[10] * z;
        m[15] += m[3] * x + m[7] * y + m[11] * z;
    }

    /** m = m * R(axis, radians), like glRotatef(degrees, axis). */
    private static void rotate(float[] m, float rad, int axis) {
        float c = (float) Math.cos(rad), s = (float) Math.sin(rad);
        int a, b;                                   // the two columns that mix
        if (axis == 0) { a = 4; b = 8; }           // X: columns y, z
        else if (axis == 1) { a = 8; b = 0; }      // Y: columns z, x
        else { a = 0; b = 4; }                     // Z: columns x, y
        for (int k = 0; k < 4; k++) {
            float ca = m[a + k], cb = m[b + k];
            m[a + k] = ca * c + cb * s;
            m[b + k] = cb * c - ca * s;
        }
    }
}
