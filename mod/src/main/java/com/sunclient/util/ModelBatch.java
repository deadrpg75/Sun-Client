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

    /*
     * Batching reads GL state (matrix, colour, texture) for every model part. Most drivers answer at once,
     * but a threaded driver (NVIDIA "Threaded optimization", some others) has to wait for its render thread,
     * and then each read can cost tens of microseconds: slower than drawing the usual way. So the reads are
     * timed, and if they are slow on this computer, batching switches itself off for the session.
     */
    private static final int READ_WARMUP = 300, READ_SAMPLES = 2000;
    private static final long READ_SLOW_NS = 8000;          // average per read; a normal read is well under 1 µs
    private static int reads;
    private static long readNs;
    private static boolean readsStall = Boolean.getBoolean("sun.test.slowGlReads");

    private static void timeRead(long ns) {
        if (readsStall || reads > READ_WARMUP + READ_SAMPLES) return;
        if (++reads <= READ_WARMUP) return;
        readNs += Math.max(0, ns);
        if (reads == READ_WARMUP + READ_SAMPLES) {
            long avg = readNs / READ_SAMPLES;
            if (avg > READ_SLOW_NS) {
                readsStall = true;
                allowed = false;
                com.sunclient.SunClient.LOG.info("Model batching off: this graphics driver takes " + (avg / 1000) + " µs per state read"
                        + " (threaded driver?), drawing models the usual way is faster here");
            } else com.sunclient.SunClient.LOG.info("Model batching: state reads take " + avg + " ns, batching stays on");
        }
    }

    /** True once the driver's state reads turned out to be slow (batching is off for this session). */
    public static boolean readsStall() { return readsStall; }

    private static boolean on() {
        long now = System.currentTimeMillis();
        if (now - checkAt > 500) {
            checkAt = now;
            com.sunclient.module.mods.Performance p = com.sunclient.module.mods.Performance.INSTANCE;
            allowed = (p == null || p.batchModels.get()) && !ItemModelCache.optiFineBlocks() && !Boolean.getBoolean("sun.nobatch") && !readsStall;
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
        if (--depth == 0) { flush(); deferKind = 0; }
    }

    // ------------------------------------------------------------------ armour of every entity, grouped
    //
    // Every leather chestplate in a match uses the same texture, so while the world's entities are drawn the armour
    // pieces (and their glints) are queued instead of drawn: per texture one group with colour and light per vertex,
    // and the glint's moving texture matrix baked into its texture coordinates. When the entity loop ends the groups
    // are drawn: bases, then overlays (in the order their textures first showed up, so a leather overlay always
    // follows its base), then all glints, which test equal depth against the armour drawn just before them.
    // Skipped (drawn at once, as before): hurt or dying entities (their red tint is texture state), OptiFine custom
    // enchantment textures, outlines, and anything drawn outside the entity loop (inventory, previews, replays).

    private static boolean deferOpen;
    private static int deferKind;                 // 0 = draw now, 1 = armour, 2 = glint
    private static float lmX = 240, lmY = 240;
    private static final int F = 14;              // x y z u v nx ny nz lu lv r g b a
    private static final class Group { int tex; boolean glint; FloatBuffer buf = BufferUtils.createFloatBuffer(F * 2048); int verts; }
    private static final java.util.LinkedHashMap<Integer, Group> GROUPS = new java.util.LinkedHashMap<Integer, Group>();
    private static final FloatBuffer COLOR = BufferUtils.createFloatBuffer(16), TM = BufferUtils.createFloatBuffer(16);
    private static final float[] tm = new float[16];
    private static long groupCheckAt;
    private static boolean groupAllowed, loggedGroups;

    /** OpenGlHelper.setLightmapTextureCoords for the lightmap unit (the entity's light). */
    public static void lightmap(float x, float y) { lmX = x; lmY = y; }
    static float lightX() { return lmX; }
    static float lightY() { return lmY; }

    /** RenderGlobal: the world's entities start / stop being drawn. */
    public static void openGroups() {
        long now = System.currentTimeMillis();
        if (now - groupCheckAt > 500) {
            groupCheckAt = now;
            com.sunclient.module.mods.Performance p = com.sunclient.module.mods.Performance.INSTANCE;
            groupAllowed = p != null && p.isEnabled() && p.groupArmour.get() && !customGlints() && !Boolean.getBoolean("sun.nogroup");
        }
        deferOpen = groupAllowed && depth == 0;
        NameTagBatch.open();
    }

    public static void closeGroups() {
        deferOpen = false;
        drawGroups();
        NameTagBatch.close();
    }

    /** An armour piece (glint = its glint pass) of e; false = draw the usual way. */
    public static boolean beginArmour(net.minecraft.entity.Entity e, boolean glint) {
        if (depth == 0) {
            if (!on()) return false;
            deferKind = 0;
            if (deferOpen && e instanceof net.minecraft.entity.EntityLivingBase) {
                net.minecraft.entity.EntityLivingBase l = (net.minecraft.entity.EntityLivingBase) e;
                if (l.hurtTime <= 0 && l.deathTime <= 0) deferKind = glint ? 2 : 1;
            }
        }
        depth++;
        return true;
    }

    private static void queue() {
        int n = verts;
        verts = 0;
        int tex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        COLOR.clear();
        GL11.glGetFloat(GL11.GL_CURRENT_COLOR, COLOR);
        float r = COLOR.get(0), g = COLOR.get(1), b = COLOR.get(2), a = COLOR.get(3);
        boolean glint = deferKind == 2;
        if (glint) { TM.clear(); GL11.glGetFloat(GL11.GL_TEXTURE_MATRIX, TM); TM.get(tm); }
        Integer key = glint ? ~tex : tex;
        Group gr = GROUPS.get(key);
        if (gr == null) {
            if (GROUPS.size() > 96) { drawGroups(); GROUPS.clear(); }
            gr = new Group(); gr.tex = tex; gr.glint = glint; GROUPS.put(key, gr);
        }
        if ((gr.verts + n) * F > gr.buf.capacity()) {
            FloatBuffer bigger = BufferUtils.createFloatBuffer(Math.max(gr.buf.capacity() * 2, (gr.verts + n) * F));
            gr.buf.position(0).limit(gr.verts * F);
            bigger.put(gr.buf);
            gr.buf = bigger;
        }
        FloatBuffer o = gr.buf;
        o.limit(o.capacity());
        o.position(gr.verts * F);
        for (int i = 0; i < n * 8; i += 8) {
            o.put(out.get(i)).put(out.get(i + 1)).put(out.get(i + 2));
            float u = out.get(i + 3), v = out.get(i + 4);
            if (glint) { float u2 = tm[0] * u + tm[4] * v + tm[12], v2 = tm[1] * u + tm[5] * v + tm[13]; u = u2; v = v2; }
            o.put(u).put(v);
            o.put(out.get(i + 5)).put(out.get(i + 6)).put(out.get(i + 7));
            o.put(lmX).put(lmY);
            o.put(r).put(g).put(b).put(a);
        }
        gr.verts += n;
    }

    private static void drawGroups() {
        boolean any = false;
        for (Group g : GROUPS.values()) if (g.verts > 0) { any = true; break; }
        if (!any) return;
        if (!loggedGroups) { loggedGroups = true; int v = 0; for (Group g : GROUPS.values()) v += g.verts; com.sunclient.SunClient.LOG.info("Grouped armour: " + GROUPS.size() + " groups, " + v + " vertices"); }
        if (OpenGlHelper.useVbo()) OpenGlHelper.glBindBuffer(OpenGlHelper.GL_ARRAY_BUFFER, 0);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        net.minecraft.client.renderer.GlStateManager.enableTexture2D();
        net.minecraft.client.renderer.GlStateManager.enableDepth();
        net.minecraft.client.renderer.GlStateManager.disableCull();
        net.minecraft.client.renderer.GlStateManager.enableAlpha();
        net.minecraft.client.renderer.GlStateManager.enableColorMaterial();
        net.minecraft.client.renderer.GlStateManager.disableBlend();
        net.minecraft.client.renderer.GlStateManager.depthMask(true);
        net.minecraft.client.renderer.GlStateManager.depthFunc(515);
        try {
            GL11.glEnableClientState(GL11.GL_VERTEX_ARRAY);
            GL11.glEnableClientState(GL11.GL_NORMAL_ARRAY);
            GL11.glEnableClientState(GL11.GL_COLOR_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glEnableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 0) net.minecraft.client.renderer.GlStateManager.enableLighting();
                else {
                    net.minecraft.client.renderer.GlStateManager.disableLighting();
                    net.minecraft.client.renderer.GlStateManager.enableBlend();
                    net.minecraft.client.renderer.GlStateManager.blendFunc(768, 1);
                    net.minecraft.client.renderer.GlStateManager.depthFunc(514);
                    net.minecraft.client.renderer.GlStateManager.depthMask(false);
                }
                for (Group g : GROUPS.values()) {
                    if (g.verts == 0 || g.glint != (pass == 1)) continue;
                    net.minecraft.client.renderer.GlStateManager.bindTexture(g.tex);
                    FloatBuffer b = g.buf;
                    int n = g.verts;
                    g.verts = 0;
                    b.limit(n * F);
                    b.position(0); GL11.glVertexPointer(3, F * 4, b.slice());
                    b.position(3); GL11.glTexCoordPointer(2, F * 4, b.slice());
                    b.position(5); GL11.glNormalPointer(F * 4, b.slice());
                    b.position(10); GL11.glColorPointer(4, F * 4, b.slice());
                    OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
                    b.position(8); GL11.glTexCoordPointer(2, F * 4, b.slice());
                    OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
                    if (!QuadIndex.draw(GL11.GL_QUADS, 0, n)) GL11.glDrawArrays(GL11.GL_QUADS, 0, n);
                }
            }
        } finally {
            for (Group g : GROUPS.values()) g.verts = 0;
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.lightmapTexUnit);
            GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            OpenGlHelper.setClientActiveTexture(OpenGlHelper.defaultTexUnit);
            GL11.glDisableClientState(GL11.GL_TEXTURE_COORD_ARRAY);
            GL11.glDisableClientState(GL11.GL_VERTEX_ARRAY);
            GL11.glDisableClientState(GL11.GL_NORMAL_ARRAY);
            GL11.glDisableClientState(GL11.GL_COLOR_ARRAY);
            net.minecraft.client.renderer.GlStateManager.resetColor();
            net.minecraft.client.renderer.GlStateManager.enableLighting();
            net.minecraft.client.renderer.GlStateManager.depthMask(true);
            net.minecraft.client.renderer.GlStateManager.depthFunc(515);
            net.minecraft.client.renderer.GlStateManager.disableBlend();
            net.minecraft.client.renderer.GlStateManager.blendFunc(770, 771);
            net.minecraft.client.renderer.GlStateManager.enableCull();
            GL11.glPopMatrix();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, lmX, lmY);
        }
    }

    private static java.lang.reflect.Field enchantProps;
    private static java.lang.reflect.Method customItemsOn;
    private static boolean glintLooked;
    /** OptiFine custom enchantment textures draw armour glints their own way, which needs the armour drawn first. */
    private static boolean customGlints() {
        try {
            if (!glintLooked) {
                glintLooked = true;
                try {
                    enchantProps = Class.forName("net.optifine.CustomItems").getDeclaredField("enchantmentProperties");
                    enchantProps.setAccessible(true);
                    customItemsOn = Class.forName("Config").getMethod("isCustomItems");
                } catch (Throwable ignored) { enchantProps = null; }
            }
            if (enchantProps == null) return false;
            return enchantProps.get(null) != null && Boolean.TRUE.equals(customItemsOn.invoke(null));
        } catch (Throwable t) { return true; }
    }

    /** ModelRenderer.render(scale) while batching: true = added to the batch (skip the original). */
    public static boolean part(ModelRenderer r, float scale) {
        if (r.isHidden || !r.showModel) return true;      // vanilla draws nothing either
        if (!supported(r, scale)) { flush(); return false; }
        MV.clear();
        long t0 = System.nanoTime();
        GL11.glGetFloat(GL11.GL_MODELVIEW_MATRIX, MV);
        timeRead(System.nanoTime() - t0);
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
        if (deferKind != 0) { queue(); return; }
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
