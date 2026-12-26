package com.sunclient.ui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;

/**
 * Draws Solar Sprint's world out of Minecraft's own block textures: a small camera that turns blocks, sprites and a
 * player skin into textured GUI quads, drawn from far to near. The textures (your resource pack's) go into one sheet
 * with smaller versions of each, so the far end of the track doesn't shimmer.
 */
final class SprintArt {
    static final int GRAVEL = 0, GRASS = 1, PLANKS = 2, RAIL = 3, LOG = 4, LOG_TOP = 5, LEAVES = 6, TNT = 7, TNT_TOP = 8, INGOT = 9,
            TALL_GRASS = 10, POPPY = 11, DANDELION = 12, DAISY = 13, LAVA = 14, WHITE = 15, SHADOW = 16, EXPLOSION = 17, SMOKE = 25;
    private static final String[] FILES = {"block/gravel", "block/grass_block_top", "block/oak_planks", "block/rail", "block/oak_log",
            "block/oak_log_top", "block/oak_leaves", "block/tnt_side", "block/tnt_top", "item/gold_ingot", "block/short_grass", "block/poppy",
            "block/dandelion", "block/oxeye_daisy", "block/lava_still", null, null,
            "particle/explosion_0", "particle/explosion_2", "particle/explosion_4", "particle/explosion_6", "particle/explosion_8",
            "particle/explosion_10", "particle/explosion_12", "particle/explosion_14",
            "particle/generic_7", "particle/generic_5", "particle/generic_3", "particle/generic_1"};
    private static final int COLS = 32, ROWS = 4, CELL = 16, GREEN = 0x7DB84F, LEAF = 0x5E9E3A;
    private static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath("sunclient", "game/sprint");

    static final float CAM_Z = 5.6f, CAM_H = 3.1f, NEAR = CAM_Z - 0.15f, FAR = -62;

    private static boolean made;
    private RenderUtil.Tex sheet = new RenderUtil.Tex(SHEET);
    private float width, focal, hy, camX, px;
    /** Haze the far end fades into. */
    private int haze;

    /** A new frame: the view's size, how far the camera is to the side, and the haze colour. */
    void begin(float w, float h, float camX, int haze) {
        if (!made) { make(); made = true; }
        width = w; hy = h * 0.32f; focal = h * 0.9f; this.camX = camX; this.haze = haze & 0xFFFFFF;
        px = (float) Minecraft.getInstance().getWindow().getGuiScale();
        sheet = new RenderUtil.Tex(SHEET);
    }

    float horizon() { return hy; }

    /** Hands over everything drawn so far (before something with another texture). */
    void flush() { sheet.draw(); sheet = new RenderUtil.Tex(SHEET); }

    // ------------------------------------------------------------------ the sheet

    private static void make() {
        NativeImage img = new NativeImage(COLS * CELL, ROWS * CELL, true);
        for (int t = 0; t < FILES.length; t++) {
            int[] p = t == WHITE ? null : t == SHADOW ? shadow() : read(FILES[t], t == GRASS || t == TALL_GRASS ? GREEN : t == LEAVES ? LEAF : 0xFFFFFF);
            if (p == null) { p = new int[256]; java.util.Arrays.fill(p, 0xFFFFFFFF); }
            if (t == LEAVES) for (int i = 0; i < 256; i++) if (p[i] >>> 24 < 128) p[i] = 0xFF24441A;    // solid, dark between the leaves
            for (int m = 0; m < ROWS; m++) {
                int s = 1 << m;                                    // each row averages s x s pixels
                for (int y = 0; y < CELL; y++) for (int x = 0; x < CELL; x++) {
                    int a = 0, r = 0, g = 0, b = 0;
                    for (int j = 0; j < s; j++) for (int i = 0; i < s; i++) {
                        int c = p[(y / s * s + j) * CELL + x / s * s + i], ca = c >>> 24;
                        a += ca; r += (c >> 16 & 255) * ca; g += (c >> 8 & 255) * ca; b += (c & 255) * ca;
                    }
                    int d = Math.max(1, a);
                    img.setPixel(t * CELL + x, m * CELL + y, a / (s * s) << 24 | r / d << 16 | g / d << 8 | b / d);
                }
            }
        }
        Minecraft.getInstance().getTextureManager().register(SHEET, new DynamicTexture(() -> "Sun Client sprint", img));
    }

    /** A 16 x 16 texture (bigger packs are thinned out, animated ones show their first frame), tinted. */
    private static int[] read(String file, int tint) {
        ResourceLocation id = ResourceLocation.withDefaultNamespace("textures/" + file + ".png");
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(id); NativeImage src = NativeImage.read(in)) {
            int[] p = new int[256];
            float k = src.getWidth() / 16f;
            for (int i = 0; i < 256; i++) {
                int c = src.getPixel((int) ((i % 16 + 0.5f) * k), (int) ((i / 16 + 0.5f) * k));
                p[i] = c & 0xFF000000 | (c >> 16 & 255) * (tint >> 16 & 255) / 255 << 16 | (c >> 8 & 255) * (tint >> 8 & 255) / 255 << 8 | (c & 255) * (tint & 255) / 255;
            }
            return p;
        } catch (Exception e) { return null; }
    }

    private static int[] shadow() {
        int[] p = new int[256];
        for (int i = 0; i < 256; i++) {
            double d = Math.hypot(i % 16 - 7.5, i / 16 - 7.5) / 8;
            p[i] = (int) (Math.max(0, 1 - d * d) * 130) << 24;
        }
        return p;
    }

    // ------------------------------------------------------------------ projection

    private float depth(float z) { return CAM_Z - Math.min(z, NEAR); }
    float sx(float x, float z) { return width / 2f + (x - camX) * focal / depth(z); }
    float sy(float y, float z) { return hy + (CAM_H - y) * focal / depth(z); }

    private static float fog(float z) { float f = Math.max(0, Math.min(1, (-z - 16) / 44)); return f * f * 0.96f; }

    private static int grey(float k, float alpha) {
        int v = Math.max(0, Math.min(255, (int) (k * 255)));
        return (int) (alpha * 255) << 24 | v << 16 | v << 8 | v;
    }

    /** One projected quad: corner i shows the texture corner (u0,v0) (u0,v1) (u1,v1) (u1,v0). */
    private void put(int tile, float size, float[] q, float u0, float v0, float u1, float v1, int c) {
        float want = size >= 16 ? 0 : (float) (Math.log(16 / Math.max(1, size)) / Math.log(2));
        int row = Math.min(ROWS - 1, (int) want);
        cell(tile, row, q, u0, v0, u1, v1, c);
        float next = want - row;                                  // fade into the smaller version instead of jumping
        if (row < ROWS - 1 && next > 0.05f) cell(tile, row + 1, q, u0, v0, u1, v1, (int) ((c >>> 24) * next) << 24 | c & 0xFFFFFF);
    }

    private void cell(int tile, int row, float[] q, float u0, float v0, float u1, float v1, int c) {
        float e = 0.004f, a = 1 - 2 * e, w = COLS, h = ROWS;
        sheet.any(q, (tile + e + u0 * a) / w, (row + e + v0 * a) / h, (tile + e + u1 * a) / w, (row + e + v1 * a) / h, c);
    }

    private void hazeOver(float[] q, float z) {
        float f = fog(z);
        if (f > 0.02f) cell(WHITE, 0, q, 0, 0, 1, 1, (int) (f * 255) << 24 | haze);
    }

    // ------------------------------------------------------------------ pieces

    /** A flat colour in screen units (sky, clouds, hills). */
    void flat(float x, float y, float w, float h, int c) { cell(WHITE, 0, new float[]{x, y, x, y + h, x + w, y + h, x + w, y}, 0, 0, 1, 1, c); }

    private float ground(float z) { float d = depth(z); return (float) (focal * px / d * Math.sqrt(CAM_H / d)); }

    /** A row of the floor, one block deep, from x0 to x1, with the texture repeated along x. */
    void row(int tile, float x0, float x1, float y, float z, float shade) {
        float za = Math.max(z, FAR), zb = Math.min(z + 1, NEAR);
        if (zb <= za) return;
        int n = depth(zb) < 3 ? 6 : depth(zb) < 8 ? 3 : 1;         // straight texture lines need short steps up close
        float size = ground((za + zb) / 2);
        boolean plain = size < 2.2f && tile != RAIL;
        for (int s = 0; s < n; s++) {
            float a = z + s / (float) n, b = z + (s + 1f) / n;
            if (b <= za || a >= zb) continue;
            b = Math.min(b, zb);
            float ya = sy(y, a), yb = sy(y, b), v0 = a - z, v1 = b - z;
            if (plain) { cell(tile, ROWS - 1, new float[]{sx(x0, a), ya, sx(x0, b), yb, sx(x1, b), yb, sx(x1, a), ya}, 0.3f, 0.3f, 0.31f, 0.31f, grey(shade, 1)); continue; }
            for (float x = x0; x < x1 - 0.001f; x++) {
                float e = Math.min(x + 1, x1);
                if (Math.min(sx(x, a), sx(x, b)) > width || Math.max(sx(e, a), sx(e, b)) < 0) continue;
                put(tile, size, new float[]{sx(x, a), ya, sx(x, b), yb, sx(e, b), yb, sx(e, a), ya}, 0, v0, e - x, v1, grey(shade, 1));
            }
        }
    }

    /** How far to the side the view reaches at this distance, in blocks. */
    float reach(float z) { return width / 2f * depth(z) / focal + Math.abs(camX) + 1; }

    void hazeRow(float z) {
        float a = Math.max(z, FAR), b = Math.min(z + 1, NEAR), y = sy(0, a);
        hazeOver(new float[]{0, y, 0, sy(0, b), width, sy(0, b), width, y}, z);
    }

    /** A box of blocks, textured in whole-block steps: its near face, the top or underside, and the side you can see. */
    void box(float x0, float x1, float y0, float y1, float z0, float z1, int side, int top, boolean grainAcross) {
        if (z1 > NEAR - 0.3f || z0 < FAR - 4) return;
        if (sx(x1, z1) < 0 && sx(x1, z0) < 0 || sx(x0, z1) > width && sx(x0, z0) > width) return;
        float size = focal * px / depth(z1);
        int n = depth(z1) < 5 ? 4 : depth(z1) < 10 ? 2 : 1;
        if (y1 < CAM_H || y0 > CAM_H) {                            // top, or the underside when it hangs above you
            float y = y1 < CAM_H ? y1 : y0;
            for (float x = x0; x < x1 - 0.001f; x++) for (float z = z0; z < z1 - 0.001f; z++) for (int s = 0; s < n; s++) {
                float e = Math.min(x + 1, x1), d = Math.min(1, z1 - z), a = z + d * s / n, b = z + d * (s + 1) / n;
                float[] q = {sx(x, a), sy(y, a), sx(x, b), sy(y, b), sx(e, b), sy(y, b), sx(e, a), sy(y, a)};
                put(top, size * 0.6f, q, 0, d * s / n, e - x, d * (s + 1) / n, grey(y == y1 ? 1f : 0.5f, 1));
                hazeOver(q, z);
            }
        }
        if (camX < x0 || camX > x1) {
            float x = camX < x0 ? x0 : x1;
            for (float y = y0; y < y1 - 0.001f; y++) for (float z = z0; z < z1 - 0.001f; z++) for (int s = 0; s < n; s++) {
                float e = Math.min(y + 1, y1), d = Math.min(1, z1 - z), a = z + d * s / n, b = z + d * (s + 1) / n;
                float[] q = {sx(x, a), sy(e, a), sx(x, a), sy(y, a), sx(x, b), sy(y, b), sx(x, b), sy(e, b)};
                put(grainAcross ? top : side, size * 0.6f, q, d * s / n, 1 - (e - y), d * (s + 1) / n, 1, grey(0.62f, 1));
                hazeOver(q, z);
            }
        }
        for (float x = x0; x < x1 - 0.001f; x++) for (float y = y0; y < y1 - 0.001f; y++) {
            float e = Math.min(x + 1, x1), f = Math.min(y + 1, y1);
            float[] q = {sx(x, z1), sy(f, z1), sx(x, z1), sy(y, z1), sx(e, z1), sy(y, z1), sx(e, z1), sy(f, z1)};
            if (grainAcross) put(side, size, new float[]{q[2], q[3], q[4], q[5], q[6], q[7], q[0], q[1]}, 0, 0, f - y, e - x, grey(0.82f, 1));
            else put(side, size, q, 0, 1 - (f - y), e - x, 1, grey(0.82f, 1));
            hazeOver(q, z1);
        }
    }

    /** A flower or grass tuft standing on the ground, facing you. */
    void plant(int tile, float x, float z, float s) {
        if (z > NEAR - 0.6f) return;
        float[] q = {sx(x - s / 2, z), sy(s, z), sx(x - s / 2, z), sy(0, z), sx(x + s / 2, z), sy(0, z), sx(x + s / 2, z), sy(s, z)};
        if (q[4] < 0 || q[0] > width) return;
        put(tile, focal * px / depth(z) * s, q, 0, 0, 1, 1, grey(0.95f, 1 - fog(z)));
    }

    /** A particle facing you, turned by {@code turn}; (u, v, part) = the piece of the picture it shows. */
    void sprite(int tile, float x, float y, float z, float s, float turn, float u, float v, float part, int c) {
        if (z > NEAR - 0.8f) return;
        float k = focal / depth(z) * s / 2, a = (float) Math.cos(turn) * k, b = (float) Math.sin(turn) * k, mx = sx(x, z), my = sy(y, z);
        cell(tile, 0, new float[]{mx - a + b, my - b - a, mx - a - b, my - b + a, mx + a - b, my + b + a, mx + a + b, my + b - a}, u, v, u + part, v + part, c);
    }

    void shadow(float x, float z, float s, float alpha) {
        if (z > NEAR - 0.6f) return;
        float a = z - s / 2, b = z + s / 2, y = 0.02f;
        cell(SHADOW, 0, new float[]{sx(x - s / 2, a), sy(y, a), sx(x - s / 2, b), sy(y, b), sx(x + s / 2, b), sy(y, b), sx(x + s / 2, a), sy(y, a)}, 0, 0, 1, 1, grey(1, alpha));
    }

    /** A gold ingot turning in the air: the item's picture with some thickness, like a dropped item. */
    void ingot(float x, float y, float z, float angle, float s) {
        if (z > NEAR - 0.6f) return;
        shadow(x, z, 0.6f, 1 - fog(z));
        float c = (float) Math.cos(angle), n = (float) Math.sin(angle), size = focal * px / depth(z) * s, h = s / 2;
        // slices from the back to the front; the way it faces decides which end that is
        float dir = c >= 0 ? 1 : -1;
        int slices = size > 24 ? 9 : 5;
        for (int i = 0; i < slices; i++) {
            float o = (i / (slices - 1f) - 0.5f) * 0.07f * dir, ox = -n * o, oz = c * o;
            float xa = x - c * h + ox, za = z - n * h + oz, xb = x + c * h + ox, zb = z + n * h + oz;
            float light = i == slices - 1 ? 0.86f + 0.14f * Math.abs(c) : 0.62f;
            put(INGOT, size * Math.max(0.35f, Math.abs(c)), new float[]{sx(xa, za), sy(y + h, za), sx(xa, za), sy(y - h, za), sx(xb, zb), sy(y - h, zb), sx(xb, zb), sy(y + h, zb)},
                    0, 0, 1, 1, grey(light, 1 - fog(z)));
        }
    }

    /** The ingot as a flat icon (screen units). */
    void icon(int tile, float x, float y, float s) { cell(tile, 0, new float[]{x, y, x, y + s, x + s, y + s, x + s, y}, 0, 0, 1, 1, 0xFFFFFFFF); }

    // ------------------------------------------------------------------ you

    /** Your player from behind. {@code run} = walk cycle, {@code slide} 0..1 = sitting low, {@code fall} = tipped over in radians. */
    void player(ResourceLocation skin, boolean slim, float x, float y, float z, float run, float swing, float slide, float fall) {
        RenderUtil.Tex t = new RenderUtil.Tex(skin);
        float s = (float) Math.sin(run) * swing, legs = 1.4f * slide;
        float right = s * 1.05f, left = -s * 1.05f;                  // right leg; the arms go the other way
        int aw = slim ? 3 : 4;
        float ax = 4 + aw / 2f;
        float[] at = {x, y - 0.5f * slide, fall, z};
        boolean rf = right > left;                                   // the limb in front is further from the camera
        for (int i = 0; i < 2; i++) {
            boolean r = (i == 0) == rf;
            if (r) part(t, at, 2, 12, 0, right + legs, -2, -12, -2, 4, 12, 4, 0, 16, 0, 32, 0.25f);
            else part(t, at, -2, 12, 0, left + legs, -2, -12, -2, 4, 12, 4, 16, 48, 0, 48, 0.25f);
        }
        float armR = left * 0.85f - 0.6f * slide, armL = right * 0.85f - 0.6f * slide;
        boolean first = armR > armL;
        arm(t, at, first, first ? armR : armL, ax, aw);
        part(t, at, 0, 24, 0, 0, -4, -12, -2, 8, 12, 4, 16, 16, 16, 32, 0.25f);
        arm(t, at, !first, first ? armL : armR, ax, aw);
        part(t, at, 0, 24, 0, -0.05f, -4, 0, -4, 8, 8, 8, 0, 0, 32, 0, 0.5f);
        t.draw();
    }

    private void arm(RenderUtil.Tex t, float[] at, boolean right, float angle, float ax, int aw) {
        if (right) part(t, at, ax, 22, 0, angle, -aw / 2f, -10, -2, aw, 12, 4, 40, 16, 40, 32, 0.25f);
        else part(t, at, -ax, 22, 0, angle, -aw / 2f, -10, -2, aw, 12, 4, 32, 48, 48, 48, 0.25f);
    }

    /** A limb (and its outer layer) in skin pixels: joint, swing, the box around the joint, both places on the skin. */
    private void part(RenderUtil.Tex t, float[] at, float jx, float jy, float jz, float swing, float x, float y, float z, int w, int h, int d,
                      int u, int v, int ou, int ov, float grow) {
        limb(t, at, jx, jy, jz, swing, x, y, z, x + w, y + h, z + d, w, h, d, u, v);
        limb(t, at, jx, jy, jz, swing, x - grow, y - grow, z - grow, x + w + grow, y + h + grow, z + d + grow, w, h, d, ou, ov);
    }

    private void limb(RenderUtil.Tex t, float[] at, float jx, float jy, float jz, float swing, float x0, float y0, float z0, float x1, float y1, float z1,
                      int w, int h, int d, int u, int v) {
        float[][] p = new float[8][];
        float c = (float) Math.cos(swing), n = (float) Math.sin(swing), fc = (float) Math.cos(at[2]), fn = (float) Math.sin(at[2]), k = 0.9375f / 16;
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? x0 : x1, y = (i & 2) == 0 ? y0 : y1, z = (i & 4) == 0 ? z0 : z1;
            float yy = jy + y * c - z * n, zz = jz + y * n + z * c;                       // swing, then tip over from the feet
            p[i] = new float[]{at[0] + (jx + x) * k, at[1] + (yy * fc + zz * fn) * k, at[3] + (zz * fc - yy * fn) * k};
        }
        // corners top left, bottom left, bottom right, top right as seen from outside; you face away (-z), your right is +x
        side(t, p[2], p[0], p[4], p[6], u + d + w, v + d, d, h, 0.62f);                       // left
        side(t, p[7], p[5], p[1], p[3], u, v + d, d, h, 0.62f);                               // right
        side(t, p[3], p[1], p[0], p[2], u + d, v + d, w, h, 0.75f);                           // front
        side(t, p[1], p[5], p[4], p[0], u + d + w, v, w, d, 0.5f);                            // underside
        side(t, p[6], p[4], p[5], p[7], u + 2 * d + w, v + d, w, h, 0.86f);                   // back
        side(t, p[7], p[3], p[2], p[6], u + d, v, w, d, 1f);                                  // top
    }

    private void side(RenderUtil.Tex t, float[] a, float[] b, float[] c, float[] d, int u, int v, int w, int h, float shade) {
        float ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2], vx = d[0] - a[0], vy = d[1] - a[1], vz = d[2] - a[2];
        float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
        if (nx * (camX - a[0]) + ny * (CAM_H - a[1]) + nz * (CAM_Z - a[2]) <= 0) return;                 // faces away
        float e = 0.02f;
        t.any(new float[]{sx(a[0], a[2]), sy(a[1], a[2]), sx(b[0], b[2]), sy(b[1], b[2]), sx(c[0], c[2]), sy(c[1], c[2]), sx(d[0], d[2]), sy(d[1], d[2])},
                (u + e) / 64f, (v + e) / 64f, (u + w - e) / 64f, (v + h - e) / 64f, grey(shade, 1));
    }
}
