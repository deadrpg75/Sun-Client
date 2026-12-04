package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GLAllocation;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;

import java.nio.IntBuffer;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * 3D Skins: the skin's outer layer (hat, jacket, sleeves, pants) drawn as real pixels with depth instead of a flat
 * shell. Each skin texture becomes six small voxel meshes (display lists, built once and kept per texture); only
 * outside faces are drawn. Players further away than "Detail distance" keep the flat layer. See MixinSkinLayers3D.
 */
public class SkinLayers3D extends Module {
    public static SkinLayers3D INSTANCE;
    public final BoolSetting hat = add(new BoolSetting("Hat", true));
    public final BoolSetting jacket = add(new BoolSetting("Jacket", true));
    public final BoolSetting sleeves = add(new BoolSetting("Sleeves", true));
    public final BoolSetting pants = add(new BoolSetting("Pants", true));
    public final BoolSetting firstPerson = add(new BoolSetting("Sleeves in first person", true));
    public final BoolSetting others = add(new BoolSetting("Other players", true));
    public final NumberSetting distance = add(new NumberSetting("Detail distance", 24, 4, 64, 4, " blocks"));

    public SkinLayers3D() {
        super("3D Skins", "Your skin's outer layer as real 3D pixels", Category.MODS, false);
        withId("skin_layers_3d");
        INSTANCE = this;
    }

    // ------------------------------------------------------------------ parts

    public static final int HAT = 0, JACKET = 1, RIGHT_SLEEVE = 2, LEFT_SLEEVE = 3, RIGHT_PANTS = 4, LEFT_PANTS = 5;
    private static final int[][] UV = {{32, 0}, {16, 32}, {40, 32}, {48, 48}, {0, 32}, {0, 48}};
    private static final float[] INFLATE = {0.5f, 0.25f, 0.25f, 0.25f, 0.25f, 0.25f};

    public static ModelRenderer part(ModelPlayer m, int p) {
        switch (p) {
            case HAT: return m.bipedHeadwear;
            case JACKET: return m.bipedBodyWear;
            case RIGHT_SLEEVE: return m.bipedRightArmwear;
            case LEFT_SLEEVE: return m.bipedLeftArmwear;
            case RIGHT_PANTS: return m.bipedRightLegwear;
            default: return m.bipedLeftLegwear;
        }
    }

    private boolean wanted(int p) {
        switch (p) {
            case HAT: return hat.on();
            case JACKET: return jacket.on();
            case RIGHT_SLEEVE: case LEFT_SLEEVE: return sleeves.on();
            default: return pants.on();
        }
    }

    // ------------------------------------------------------------------ hooks (MixinSkinLayers3D)

    /**
     * Before ModelPlayer.render: hides the flat wear parts this mod replaces and returns them as a bit mask
     * (0 = draw vanilla). {@code onlyMask} limits it to some parts (first-person arms).
     */
    public static int before(ModelPlayer model, Entity e, boolean slim, int onlyMask) {
        SkinLayers3D m = INSTANCE;
        if (m == null || !m.isEnabled()) return 0;
        Minecraft mc = Minecraft.getMinecraft();
        if (e != null) {
            if (!(e instanceof AbstractClientPlayer)) return 0;
            if (e != mc.thePlayer && !m.others.on()) return 0;
            Entity view = mc.getRenderViewEntity();
            double d = m.distance.get();
            if (view != null && view != e && e.getDistanceSqToEntity(view) > d * d) return 0;
        }
        Skin skin = skin(slim);
        if (skin == null) return 0;
        int mask = 0;
        for (int p = 0; p < 6; p++) {
            if ((onlyMask & (1 << p)) == 0 || !m.wanted(p)) continue;
            ModelRenderer r = part(model, p);
            if (r == null || !r.showModel || r.isHidden || skin.empty[p]) continue;
            r.showModel = false;
            mask |= 1 << p;
        }
        current = mask != 0 ? skin : null;
        return mask;
    }

    /** After ModelPlayer.render: shows the parts again and draws their voxels in the part's own pose. */
    public static void after(ModelPlayer model, Entity e, int mask, float scale) {
        if (mask == 0) return;
        Skin skin = current;
        current = null;
        GlStateManager.pushMatrix();
        if (e != null && e.isSneaking()) GlStateManager.translate(0.0F, 0.2F, 0.0F);
        for (int p = 0; p < 6; p++) {
            if ((mask & (1 << p)) == 0) continue;
            ModelRenderer r = part(model, p);
            r.showModel = true;
            if (skin == null) continue;
            int list = skin.list(p, r);
            if (list == 0) continue;
            GlStateManager.pushMatrix();
            r.postRender(scale);
            if (scale != 0.0625f) GlStateManager.scale(scale * 16, scale * 16, scale * 16);
            GlStateManager.callList(list);
            GlStateManager.popMatrix();
        }
        GlStateManager.popMatrix();
    }

    private static Skin current;

    // ------------------------------------------------------------------ meshes, one set per skin texture

    private static final Map<Long, Skin> SKINS = new HashMap<Long, Skin>();
    private static long lastSweep;

    /** The mesh set for the texture bound right now (the skin the model is about to draw with). */
    private static Skin skin(boolean slim) {
        int tex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        if (tex <= 0) return null;
        long now = System.currentTimeMillis();
        long key = ((long) tex << 1) | (slim ? 1 : 0);
        Skin s = SKINS.get(key);
        if (s == null || now - s.checked > 2000) {
            // read the texture again now and then: the id may be reused, or a downloaded skin replaces the default
            int[] px = readBound();
            if (px == null) return null;
            int hash = java.util.Arrays.hashCode(px);
            if (s == null || s.hash != hash) {
                if (s != null) s.delete();
                s = new Skin(px, texW, texH, slim, hash);
                if (Boolean.getBoolean("vortex.skins3d.dump")) dump(px, texW, texH, tex);
                SKINS.put(key, s);
            }
            s.checked = now;
        }
        s.used = now;
        if (now - lastSweep > 30000) {
            lastSweep = now;
            for (Iterator<Skin> it = SKINS.values().iterator(); it.hasNext(); ) {
                Skin o = it.next();
                if (now - o.used > 60000) { o.delete(); it.remove(); }
            }
        }
        return s;
    }

    private static int texW, texH;

    /** Test only: the texture as read back, to compare with the skin file. */
    private static void dump(int[] px, int w, int h, int tex) {
        try {
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            img.setRGB(0, 0, w, h, px, 0, w);
            javax.imageio.ImageIO.write(img, "png", new java.io.File(Minecraft.getMinecraft().mcDataDir, "skins3d-" + tex + ".png"));
        } catch (Exception ignored) {}
    }

    private static int[] readBound() {
        int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        // skins are 64x64 (or 64x32 legacy), HD skins a multiple of that
        if (w < 64 || w > 1024 || (h != w && h != w / 2) || w % 64 != 0) return null;
        IntBuffer buf = BufferUtils.createIntBuffer(w * h);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, buf);
        int[] px = new int[w * h];
        buf.get(px);
        texW = w;
        texH = h;
        return px;
    }

    private static final class Skin {
        final int[] px;
        final int w, h, k, hash;
        final boolean slim;
        final boolean[] empty = new boolean[6];
        final int[] lists = new int[6];
        final boolean[] built = new boolean[6];
        long checked, used;

        Skin(int[] px, int w, int h, boolean slim, int hash) {
            this.px = px; this.w = w; this.h = h; this.k = w / 64; this.slim = slim; this.hash = hash;
            for (int p = 0; p < 6; p++) empty[p] = h == w / 2 && p != HAT;   // legacy skins only have a hat
        }

        int list(int p, ModelRenderer r) {
            if (built[p]) return lists[p];
            built[p] = true;
            if (r.cubeList.isEmpty()) return 0;
            ModelBox b = r.cubeList.get(0);
            lists[p] = build(p, b);
            if (lists[p] == 0) empty[p] = true;
            return lists[p];
        }

        void delete() {
            for (int p = 0; p < 6; p++) if (lists[p] != 0) { GLAllocation.deleteDisplayLists(lists[p]); lists[p] = 0; }
        }

        /** Logical skin pixel (64-wide coordinates) as ARGB. */
        int at(int u, int v) {
            int x = u * k + k / 2, y = v * k + k / 2;
            if (x < 0 || y < 0 || x >= w || y >= h) return 0;
            return px[y * w + x];
        }

        private int build(int p, ModelBox b) {
            float inf = INFLATE[p];
            // ModelBox keeps the box before inflation: the pixel grid is its size, the voxels fill the inflated box
            int W = Math.round(b.posX2 - b.posX1), H = Math.round(b.posY2 - b.posY1), D = Math.round(b.posZ2 - b.posZ1);
            if (W <= 0 || H <= 0 || D <= 0) return 0;
            int tu = UV[p][0], tv = UV[p][1];
            int[] cell = new int[W * H * D];
            java.util.Arrays.fill(cell, -1);
            // the six faces as ModelBox lays them out: plane origin, u and v directions (box units 0..1), uv rect
            float[][] faces = {
                    {0, 0, 0, 1, 0, 0, 0, 1, 0, tu + D, tv + D, tu + D + W, tv + D + H},                     // front
                    {1, 0, 1, -1, 0, 0, 0, 1, 0, tu + D + W + D, tv + D, tu + 2 * D + 2 * W, tv + D + H},     // back
                    {1, 0, 0, 0, 0, 1, 0, 1, 0, tu + D + W, tv + D, tu + D + W + D, tv + D + H},             // +x side
                    {0, 0, 1, 0, 0, -1, 0, 1, 0, tu, tv + D, tu + D, tv + D + H},                            // -x side
                    {0, 0, 1, 1, 0, 0, 0, 0, -1, tu + D, tv, tu + D + W, tv + D},                            // top
                    {0, 1, 0, 1, 0, 0, 0, 0, 1, tu + D + W, tv + D, tu + D + W + W, tv},                     // bottom
            };
            int count = 0;
            for (float[] f : faces) {
                float u1 = f[9], v1 = f[10], u2 = f[11], v2 = f[12];
                int ua = (int) Math.min(u1, u2), ub = (int) Math.max(u1, u2), va = (int) Math.min(v1, v2), vb = (int) Math.max(v1, v2);
                for (int u = ua; u < ub; u++) for (int v = va; v < vb; v++) {
                    if ((at(u, v) >>> 24) <= 25) continue;
                    float s = (u + 0.5f - u1) / (u2 - u1), t = (v + 0.5f - v1) / (v2 - v1);
                    int cx = clamp((int) Math.floor((f[0] + s * f[3] + t * f[6]) * W), W);
                    int cy = clamp((int) Math.floor((f[1] + s * f[4] + t * f[7]) * H), H);
                    int cz = clamp((int) Math.floor((f[2] + s * f[5] + t * f[8]) * D), D);
                    int i = (cz * H + cy) * W + cx;
                    if (cell[i] < 0) { cell[i] = u | (v << 8); count++; }
                }
            }
            if (count == 0) return 0;

            float x0 = b.posX1 - inf, y0 = b.posY1 - inf, z0 = b.posZ1 - inf;
            float sx = (W + 2 * inf) / W, sy = (H + 2 * inf) / H, sz = (D + 2 * inf) / D;
            final float S = 0.0625f;
            int list = GLAllocation.generateDisplayLists(1);
            GL11.glNewList(list, GL11.GL_COMPILE);
            Tessellator tes = Tessellator.getInstance();
            WorldRenderer wr = tes.getWorldRenderer();
            wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_NORMAL);
            int[] dims = {W, H, D};
            int[] c = new int[3];
            for (int z = 0; z < D; z++) for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                int id = cell[(z * H + y) * W + x];
                if (id < 0) continue;
                float tu0 = ((id & 0xFF) + 0.5f) / 64f, tv0 = ((id >> 8) + 0.5f) / (h / (float) k);
                float[] lo = {x0 + x * sx, y0 + y * sy, z0 + z * sz};
                float[] hi = {lo[0] + sx, lo[1] + sy, lo[2] + sz};
                for (int axis = 0; axis < 3; axis++) for (int sign = -1; sign <= 1; sign += 2) {
                    c[0] = x; c[1] = y; c[2] = z;
                    c[axis] += sign;
                    if (c[axis] >= 0 && c[axis] < dims[axis]) {
                        int n = cell[(c[2] * H + c[1]) * W + c[0]];
                        if (n >= 0) continue;                                       // a neighbour covers it
                        if (!shell(c[0], c[1], c[2], W, H, D)) continue;            // faces into the body
                    }
                    face(wr, axis, sign, lo, hi, tu0, tv0, S);
                }
            }
            tes.draw();
            GL11.glEndList();
            return list;
        }
    }

    private static int clamp(int v, int n) { return v < 0 ? 0 : v >= n ? n - 1 : v; }

    private static boolean shell(int x, int y, int z, int W, int H, int D) {
        return x == 0 || y == 0 || z == 0 || x == W - 1 || y == H - 1 || z == D - 1;
    }

    /** One outside face, counter-clockwise seen from outside, with the colour of one skin pixel. */
    private static void face(WorldRenderer wr, int axis, int sign, float[] lo, float[] hi, float u, float v, float S) {
        int j = (axis + 1) % 3, k = (axis + 2) % 3;
        float plane = sign > 0 ? hi[axis] : lo[axis];
        float[][] corners = sign > 0
                ? new float[][]{{lo[j], lo[k]}, {hi[j], lo[k]}, {hi[j], hi[k]}, {lo[j], hi[k]}}
                : new float[][]{{lo[j], lo[k]}, {lo[j], hi[k]}, {hi[j], hi[k]}, {hi[j], lo[k]}};
        float nx = axis == 0 ? sign : 0, ny = axis == 1 ? sign : 0, nz = axis == 2 ? sign : 0;
        float[] pos = new float[3];
        for (float[] cr : corners) {
            pos[axis] = plane; pos[j] = cr[0]; pos[k] = cr[1];
            wr.pos(pos[0] * S, pos[1] * S, pos[2] * S).tex(u, v).normal(nx, ny, nz).endVertex();
        }
    }
}
