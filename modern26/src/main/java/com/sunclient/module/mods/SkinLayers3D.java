package com.sunclient.module.mods;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sunclient.module.Module;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

/**
 * 3D Skins: the skin's outer layer (hat, jacket, sleeves, pants) drawn as real pixels with depth instead of a flat
 * shell. Each skin becomes six small voxel meshes, built once per skin; only outside faces are drawn. Players
 * further away than "Detail distance" keep the flat layer. Hooks: PlayerModelMixin (picks the meshes for the skin
 * being drawn), ModelPartMixin (draws a mesh instead of the part's box), AvatarRendererMixin (first-person arm).
 */
public final class SkinLayers3D extends Module {
    public static SkinLayers3D INSTANCE;
    public final Setting.Bool hat = add(new Setting.Bool("Hat", true));
    public final Setting.Bool jacket = add(new Setting.Bool("Jacket", true));
    public final Setting.Bool sleeves = add(new Setting.Bool("Sleeves", true));
    public final Setting.Bool pants = add(new Setting.Bool("Pants", true));
    public final Setting.Bool firstPerson = add(new Setting.Bool("Sleeves in first person", true));
    public final Setting.Bool others = add(new Setting.Bool("Other players", true));
    public final Setting.Num distance = add(new Setting.Num("Detail distance", 24, 4, 64, 4).suffix(" blocks"));

    public SkinLayers3D() {
        super("skin_layers_3d", "3D Skins", "Your skin's outer layer as real 3D pixels", Category.VISUAL, false);
        INSTANCE = this;
    }

    // ------------------------------------------------------------------ parts

    public static final int HAT = 0, JACKET = 1, RIGHT_SLEEVE = 2, LEFT_SLEEVE = 3, RIGHT_PANTS = 4, LEFT_PANTS = 5;
    private static final int[][] UV = {{32, 0}, {16, 32}, {40, 32}, {48, 48}, {0, 32}, {0, 48}};
    private static final float[] INFLATE = {0.5f, 0.25f, 0.25f, 0.25f, 0.25f, 0.25f};
    /** Box origin and size per part as PlayerModel builds them (wide arms; slim arms are 3 wide). */
    private static final float[][] BOX = {
            {-4, -8, -4, 8, 8, 8}, {-4, 0, -2, 8, 12, 4}, {-3, -2, -2, 4, 12, 4}, {-1, -2, -2, 4, 12, 4}, {-2, 0, -2, 4, 12, 4}, {-2, 0, -2, 4, 12, 4}};
    private static final float[][] BOX_SLIM_ARMS = {{-2, -2, -2, 3, 12, 4}, {-1, -2, -2, 3, 12, 4}};

    private static ModelPart part(PlayerModel m, int p) {
        switch (p) {
            case HAT: return m.hat;
            case JACKET: return m.jacket;
            case RIGHT_SLEEVE: return m.rightSleeve;
            case LEFT_SLEEVE: return m.leftSleeve;
            case RIGHT_PANTS: return m.rightPants;
            default: return m.leftPants;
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

    // ------------------------------------------------------------------ hooks

    /** The mesh each wear part draws right now (set just before the model is drawn). */
    private static final Map<ModelPart, Mesh> ACTIVE = new IdentityHashMap<>();

    /** PlayerModel.setupAnim: picks this player's meshes, or none. */
    public static void assign(PlayerModel model, AvatarRenderState state, boolean slim) {
        SkinLayers3D m = INSTANCE;
        Skin skin = null;
        if (m != null && m.on() && state != null && state.skin != null) {
            Minecraft mc = Minecraft.getInstance();
            boolean you = mc.player != null && state.id == mc.player.getId();
            double d = m.distance.get();
            if ((you || m.others.on()) && (you || state.distanceToCameraSq <= d * d)) skin = skin(state.skin.body().texturePath(), slim);
        }
        for (int p = 0; p < 6; p++) {
            ModelPart r = part(model, p);
            if (skin == null || !m.wanted(p)) ACTIVE.remove(r);
            else {
                Mesh mesh = skin.mesh(p);
                if (mesh == null) ACTIVE.remove(r); else ACTIVE.put(r, mesh);
            }
        }
    }

    /** AvatarRenderer.renderHand: the first-person arm draws with this skin. */
    public static void assignArms(PlayerModel model, Identifier texture, boolean slim) {
        SkinLayers3D m = INSTANCE;
        Skin skin = m != null && m.on() && m.sleeves.on() && m.firstPerson.on() ? skin(texture, slim) : null;
        for (int p = RIGHT_SLEEVE; p <= LEFT_SLEEVE; p++) {
            ModelPart r = part(model, p);
            Mesh mesh = skin == null ? null : skin.mesh(p);
            if (mesh == null) ACTIVE.remove(r); else ACTIVE.put(r, mesh);
        }
    }

    /** ModelPart.compile: draws the voxels instead of the flat box. Returns false to let vanilla draw. */
    public static boolean draw(ModelPart part, PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
        if (ACTIVE.isEmpty()) return false;
        Mesh mesh = ACTIVE.get(part);
        if (mesh == null) return false;
        mesh.emit(pose, out, light, overlay, color);
        return true;
    }

    // ------------------------------------------------------------------ meshes, one set per skin

    private static final Map<String, Skin> SKINS = new HashMap<>();
    private static long lastSweep;

    private static Skin skin(Identifier tex, boolean slim) {
        if (tex == null) return null;
        long now = System.currentTimeMillis();
        String key = tex + (slim ? "#slim" : "");
        net.minecraft.client.renderer.texture.TextureHandle t = Minecraft.getInstance().getTextureManager().getTexture(tex);
        Skin s = SKINS.get(key);
        if (s == null || s.texture != t || (s.px == null && now - s.made > 3000)) {
            s = new Skin(t, pixels(tex, t), slim, now);
            SKINS.put(key, s);
        }
        s.used = now;
        if (now - lastSweep > 30000) {
            lastSweep = now;
            for (Iterator<Skin> it = SKINS.values().iterator(); it.hasNext(); ) if (now - it.next().used > 60000) it.remove();
        }
        return s.px == null ? null : s;
    }

    /** ARGB pixels: downloaded skins keep theirs in memory, built-in ones are read from the resource packs. */
    private static int[][] pixels(Identifier id, net.minecraft.client.renderer.texture.TextureHandle t) {
        try {
            int[][] cached = com.sunclient.hooks.SkinPixels.get(id);
            if (cached != null) return cached;
            Optional<net.minecraft.server.packs.resources.Resource> r = Minecraft.getInstance().getResourceManager().getResource(id);
            if (r.isEmpty()) return null;
            try (InputStream in = r.get().open(); NativeImage img = NativeImage.read(in)) { return read(img); }
        } catch (Exception e) {
            return null;
        }
    }

    private static int[][] read(NativeImage img) {
        int w = img.getWidth(), h = img.getHeight();
        if (w < 64 || w > 1024 || w % 64 != 0 || (h != w && h != w / 2)) return null;
        int[][] px = new int[h][w];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y][x] = img.getPixel(x, y);
        return px;
    }

    private static final class Skin {
        final net.minecraft.client.renderer.texture.TextureHandle texture;
        final int[][] px;
        final boolean slim;
        final long made;
        long used;
        final Mesh[] meshes = new Mesh[6];
        final boolean[] built = new boolean[6];

        Skin(net.minecraft.client.renderer.texture.TextureHandle texture, int[][] px, boolean slim, long now) { this.texture = texture; this.px = px; this.slim = slim; this.made = now; }

        Mesh mesh(int p) {
            if (!built[p]) { built[p] = true; meshes[p] = build(p); }
            return meshes[p];
        }

        int at(int u, int v) {
            int w = px[0].length, k = w / 64;
            int x = u * k + k / 2, y = v * k + k / 2;
            return y < px.length && x < w ? px[y][x] : 0;
        }

        private Mesh build(int p) {
            int w = px[0].length, h = px.length, k = w / 64;
            if (h == w / 2 && p != HAT) return null;          // legacy 64x32 skins only have a hat
            float[] box = slim && (p == RIGHT_SLEEVE || p == LEFT_SLEEVE) ? BOX_SLIM_ARMS[p - RIGHT_SLEEVE] : BOX[p];
            int W = (int) box[3], H = (int) box[4], D = (int) box[5];
            float inf = INFLATE[p];
            int tu = UV[p][0], tv = UV[p][1];
            int[] cell = new int[W * H * D];
            java.util.Arrays.fill(cell, -1);
            // the six faces as the model's box lays them out: plane origin, u and v directions (box units), uv rect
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
            if (count == 0) return null;

            float x0 = box[0] - inf, y0 = box[1] - inf, z0 = box[2] - inf;
            float sx = (W + 2 * inf) / W, sy = (H + 2 * inf) / H, sz = (D + 2 * inf) / D;
            float texH = h / (float) k;
            Mesh mesh = new Mesh(count * 6);
            int[] dims = {W, H, D};
            int[] c = new int[3];
            float[] lo = new float[3], hi = new float[3];
            for (int z = 0; z < D; z++) for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
                int id = cell[(z * H + y) * W + x];
                if (id < 0) continue;
                float tu0 = ((id & 0xFF) + 0.5f) / 64f, tv0 = ((id >> 8) + 0.5f) / texH;
                lo[0] = x0 + x * sx; lo[1] = y0 + y * sy; lo[2] = z0 + z * sz;
                hi[0] = lo[0] + sx; hi[1] = lo[1] + sy; hi[2] = lo[2] + sz;
                for (int axis = 0; axis < 3; axis++) for (int sign = -1; sign <= 1; sign += 2) {
                    c[0] = x; c[1] = y; c[2] = z;
                    c[axis] += sign;
                    if (c[axis] >= 0 && c[axis] < dims[axis]) {
                        if (cell[(c[2] * H + c[1]) * W + c[0]] >= 0) continue;             // a neighbour covers it
                        if (!shell(c[0], c[1], c[2], W, H, D)) continue;                  // faces into the body
                    }
                    mesh.face(axis, sign, lo, hi, tu0, tv0);
                }
            }
            return mesh;
        }
    }

    private static int clamp(int v, int n) { return v < 0 ? 0 : v >= n ? n - 1 : v; }

    private static boolean shell(int x, int y, int z, int W, int H, int D) {
        return x == 0 || y == 0 || z == 0 || x == W - 1 || y == H - 1 || z == D - 1;
    }

    /** Quads in model units (1/16 block): per vertex x, y, z, u, v; one normal per quad. */
    private static final class Mesh {
        float[] v;
        byte[] n;
        int quads;

        Mesh(int capacity) { v = new float[capacity * 20]; n = new byte[capacity]; }

        void face(int axis, int sign, float[] lo, float[] hi, float u, float tv) {
            if (quads == n.length) { v = java.util.Arrays.copyOf(v, v.length * 2); n = java.util.Arrays.copyOf(n, n.length * 2); }
            int j = (axis + 1) % 3, k = (axis + 2) % 3;
            float plane = sign > 0 ? hi[axis] : lo[axis];
            float[][] corners = sign > 0
                    ? new float[][]{{lo[j], lo[k]}, {hi[j], lo[k]}, {hi[j], hi[k]}, {lo[j], hi[k]}}
                    : new float[][]{{lo[j], lo[k]}, {lo[j], hi[k]}, {hi[j], hi[k]}, {hi[j], lo[k]}};
            int o = quads * 20;
            float[] pos = new float[3];
            for (float[] cr : corners) {
                pos[axis] = plane; pos[j] = cr[0]; pos[k] = cr[1];
                v[o++] = pos[0] / 16f; v[o++] = pos[1] / 16f; v[o++] = pos[2] / 16f; v[o++] = u; v[o++] = tv;
            }
            n[quads++] = (byte) (axis * 2 + (sign > 0 ? 1 : 0));
        }

        void emit(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color) {
            Matrix4f m = pose.pose();
            Vector3f[] normals = new Vector3f[6];
            for (int i = 0; i < 6; i++) {
                int axis = i / 2;
                float s = (i & 1) == 1 ? 1 : -1;
                normals[i] = pose.transformNormal(axis == 0 ? s : 0, axis == 1 ? s : 0, axis == 2 ? s : 0, new Vector3f());
            }
            Vector3f p = new Vector3f();
            for (int q = 0; q < quads; q++) {
                Vector3f nn = normals[n[q]];
                int o = q * 20;
                for (int i = 0; i < 4; i++, o += 5) {
                    m.transformPosition(v[o], v[o + 1], v[o + 2], p);
                    out.addVertex(p.x(), p.y(), p.z(), color, v[o + 3], v[o + 4], overlay, light, nn.x(), nn.y(), nn.z());
                }
            }
        }
    }
}
