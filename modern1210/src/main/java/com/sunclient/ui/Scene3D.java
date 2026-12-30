package com.sunclient.ui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The minigames' little 3D world, as on 1.8.9: a perspective camera, Minecraft's own block textures and your player
 * model with elytra or your own wings. Every face is projected to the screen, sorted from far to near and handed over
 * as textured GUI quads, so the scene sits in the menu like any other picture.
 */
final class Scene3D {
    static final int GRASS_TOP = 0, GRASS_SIDE = 1, DIRT = 2, STONE_BRICKS = 3, QUARTZ = 4, QUARTZ_TOP = 5, OBSIDIAN = 6, END_STONE = 7,
            PLANKS = 8, LAVA = 9, WOOL = 10;   // WOOL + the dye's id (0 white .. 15 black)
    private static final String[] FILES = {"grass_block_top", null, "dirt", "stone_bricks", "quartz_block_side", "quartz_block_top",
            "obsidian", "end_stone", "oak_planks", "lava_still"};
    private static final String[] DYES = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray", "light_gray",
            "cyan", "purple", "blue", "brown", "green", "red", "black"};
    private static final int CELLS = 32, CELL = 16, GREEN = 0x7DB84F;
    private static final ResourceLocation SHEET = ResourceLocation.fromNamespaceAndPath("sunclient", "game/blocks");
    static final ResourceLocation ELYTRA = ResourceLocation.withDefaultNamespace("textures/entity/equipment/wings/elytra.png");
    private static boolean made;

    private static final class Face {
        final ResourceLocation tex; final float[] q; final float u0, v0, u1, v1, depth; final int c;
        Face(ResourceLocation tex, float[] q, float u0, float v0, float u1, float v1, float depth, int c) {
            this.tex = tex; this.q = q; this.u0 = u0; this.v0 = v0; this.u1 = u1; this.v1 = v1; this.depth = depth; this.c = c;
        }
    }

    private final List<Face> faces = new ArrayList<>();
    private float w, h, f, cx, cy, cz;
    private float ys, yc, ps, pc;

    /** A new frame: screen size, vertical field of view, the camera's place, its turn and how far it looks down. */
    void begin(float w, float h, float fov, float x, float y, float z, float yaw, float pitch) {
        if (!made) { make(); made = true; }
        faces.clear();
        this.w = w; this.h = h; cx = x; cy = y; cz = z;
        f = (float) (h / 2 / Math.tan(Math.toRadians(fov) / 2));
        ys = (float) Math.sin(Math.toRadians(yaw)); yc = (float) Math.cos(Math.toRadians(yaw));
        ps = (float) Math.sin(Math.toRadians(pitch)); pc = (float) Math.cos(Math.toRadians(pitch));
    }

    /** Camera space: x right, y up, looking along -z. */
    private float[] view(float x, float y, float z) {
        x -= cx; y -= cy; z -= cz;
        float x1 = x * yc + z * ys, z1 = -x * ys + z * yc;
        return new float[]{x1, y * pc - z1 * ps, y * ps + z1 * pc};
    }

    /** One face (corners in order around it, any direction) with the picture rectangle u0..u1 / v0..v1. */
    private void face(ResourceLocation tex, float[][] p, float[] centre, float u0, float v0, float u1, float v1, float shade, float alpha, int tint) {
        // the face's normal, pointing away from the middle of its box
        float ax = p[1][0] - p[0][0], ay = p[1][1] - p[0][1], az = p[1][2] - p[0][2];
        float bx = p[3][0] - p[0][0], by = p[3][1] - p[0][1], bz = p[3][2] - p[0][2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float mx = (p[0][0] + p[2][0]) / 2, my = (p[0][1] + p[2][1]) / 2, mz = (p[0][2] + p[2][2]) / 2;
        if (nx * (mx - centre[0]) + ny * (my - centre[1]) + nz * (mz - centre[2]) < 0) { nx = -nx; ny = -ny; nz = -nz; }
        if (nx * (cx - mx) + ny * (cy - my) + nz * (cz - mz) <= 0) return;           // faces away
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len == 0) return;
        float light = 0.6f + 0.4f * Math.max(0, (nx * 0.2f + ny * 0.92f + nz * 0.35f) / len) + 0.08f * Math.abs(nz / len);
        float[] q = new float[8];
        float depth = 0;
        for (int i = 0; i < 4; i++) {
            float[] v = view(p[i][0], p[i][1], p[i][2]);
            if (v[2] > -0.05f) return;
            q[i * 2] = w / 2 + v[0] / -v[2] * f;
            q[i * 2 + 1] = h / 2 - v[1] / -v[2] * f;
            depth += -v[2];
        }
        float k = Math.min(1.25f, shade * Math.min(1, light));
        int r = Math.min(255, (int) ((tint >> 16 & 255) * k)), g = Math.min(255, (int) ((tint >> 8 & 255) * k)), b = Math.min(255, (int) ((tint & 255) * k));
        faces.add(new Face(tex, q, u0, v0, u1, v1, depth / 4, (int) (alpha * 255) << 24 | r << 16 | g << 8 | b));
    }

    // ------------------------------------------------------------------ blocks

    /** One block filling (x, y, z) to (x + 1, y + 1, z + 1). */
    void block(int top, int side, int bottom, float x, float y, float z, float bright) {
        float[] m = {x + 0.5f, y + 0.5f, z + 0.5f};
        float x1 = x + 1, y1 = y + 1, z1 = z + 1;
        tile(top, new float[][]{{x, y1, z}, {x, y1, z1}, {x1, y1, z1}, {x1, y1, z}}, m, bright);
        tile(bottom, new float[][]{{x, y, z1}, {x, y, z}, {x1, y, z}, {x1, y, z1}}, m, bright);
        tile(side, new float[][]{{x, y1, z1}, {x, y, z1}, {x1, y, z1}, {x1, y1, z1}}, m, bright);
        tile(side, new float[][]{{x1, y1, z}, {x1, y, z}, {x, y, z}, {x, y1, z}}, m, bright);
        tile(side, new float[][]{{x, y1, z}, {x, y, z}, {x, y, z1}, {x, y1, z1}}, m, bright);
        tile(side, new float[][]{{x1, y1, z1}, {x1, y, z1}, {x1, y, z}, {x1, y1, z}}, m, bright);
    }

    void block(int all, float x, float y, float z, float bright) { block(all, all, all, x, y, z, bright); }

    /** A grass block: green top, grass sides, dirt underneath. */
    void grass(float x, float y, float z, float bright) { block(GRASS_TOP, GRASS_SIDE, DIRT, x, y, z, bright); }

    private void tile(int t, float[][] p, float[] centre, float bright) {
        float e = 0.004f;
        face(SHEET, p, centre, (t + e) / CELLS, e, (t + 1 - e) / CELLS, 1 - e, bright, 1, 0xFFFFFF);
    }

    /** A flat floor of one texture, repeated every {@code repeat} blocks, at height y. */
    void plane(int t, float x0, float z0, float x1, float z1, float y, float repeat, float shade) {
        int nx = Math.max(1, Math.round(Math.abs(x1 - x0) / repeat)), nz = Math.max(1, Math.round(Math.abs(z1 - z0) / repeat));
        float sx = (x1 - x0) / nx, sz = (z1 - z0) / nz;
        for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) {
            float a = x0 + i * sx, b = z0 + k * sz;
            tile(t, new float[][]{{a, y, b}, {a, y, b + sz}, {a + sx, y, b + sz}, {a + sx, y, b}}, new float[]{a + sx / 2, y - 1, b + sz / 2}, shade);
        }
    }

    // ------------------------------------------------------------------ players

    /** What a player wears on the back: nothing, elytra, or one of the Sun Client wings. */
    static final class Back {
        final ResourceLocation tex; final boolean elytra;
        private Back(ResourceLocation tex, boolean elytra) { this.tex = tex; this.elytra = elytra; }
        static Back elytra() { return new Back(ELYTRA, true); }
        static Back wings(ResourceLocation tex) { return new Back(tex, false); }
    }

    /**
     * A player model, feet at (x, y, z), facing yaw (0 = toward +z), as 1.8.9's minigames draw it. {@code bodyPitch}
     * tips the whole body forward (flying), {@code run} = walk cycle (-1 = still), {@code back} = elytra or wings
     * ({@code spread} 0 folded .. 1 open, {@code flap} a beat), {@code alpha} below 1 = a see-through ghost.
     */
    void player(ResourceLocation skin, boolean slim, float x, float y, float z, float yaw, float bodyPitch, float run, float slide,
                Back back, float spread, float flap, float alpha) {
        float[][] rot = new float[6][3];                     // head, body, right arm, left arm, right leg, left leg (x, y, z)
        if (run >= 0) {
            float s = (float) Math.sin(run), amp = 1.1f;
            rot[2][0] = s * amp * 0.8f; rot[3][0] = -s * amp * 0.8f;
            rot[4][0] = -s * amp; rot[5][0] = s * amp;
        }
        if (bodyPitch > 30) {                                // gliding: arms back along the body, eyes where you fly
            rot[2][2] = 0.35f; rot[3][2] = -0.35f;
            rot[2][0] = 0.2f; rot[3][0] = 0.2f;
            rot[0][0] = (float) -Math.toRadians(Math.min(85, bodyPitch));
        }
        if (slide > 0) {
            rot[4][0] = -1.4f * slide; rot[5][0] = -1.3f * slide;
            rot[2][0] = -0.6f * slide; rot[3][0] = -0.6f * slide;
        }
        Matrix4f m = new Matrix4f().translate(x, y, z).rotateY((float) Math.toRadians(180 - yaw));
        if (slide > 0) m.translate(0, -0.55f * slide, 0);
        if (bodyPitch != 0) m.translate(0, 0.9f, 0).rotateX((float) Math.toRadians(-bodyPitch)).translate(0, -0.9f, 0);
        m.scale(-1, -1, 1).scale(0.9375f).translate(0, -1.501f, 0);
        Matrix4f px = new Matrix4f(m).scale(1 / 16f);
        float aw = slim ? 3 : 4, ay = slim ? 2.5f : 2;
        // inner parts, then the outer layer just around them
        part(skin, px, 0, 0, 0, rot[0], -4, -8, -4, 8, 8, 8, 0, 0, 0, false, alpha);
        part(skin, px, 0, 0, 0, rot[0], -4, -8, -4, 8, 8, 8, 32, 0, 0.5f, false, alpha);
        part(skin, px, 0, 0, 0, rot[1], -4, 0, -2, 8, 12, 4, 16, 16, 0, false, alpha);
        part(skin, px, 0, 0, 0, rot[1], -4, 0, -2, 8, 12, 4, 16, 32, 0.25f, false, alpha);
        part(skin, px, -5, ay, 0, rot[2], slim ? -2 : -3, -2, -2, aw, 12, 4, 40, 16, 0, false, alpha);
        part(skin, px, -5, ay, 0, rot[2], slim ? -2 : -3, -2, -2, aw, 12, 4, 40, 32, 0.25f, false, alpha);
        part(skin, px, 5, ay, 0, rot[3], -1, -2, -2, aw, 12, 4, 32, 48, 0, false, alpha);
        part(skin, px, 5, ay, 0, rot[3], -1, -2, -2, aw, 12, 4, 48, 48, 0.25f, false, alpha);
        part(skin, px, -1.9f, 12, 0, rot[4], -2, 0, -2, 4, 12, 4, 0, 16, 0, false, alpha);
        part(skin, px, -1.9f, 12, 0, rot[4], -2, 0, -2, 4, 12, 4, 0, 32, 0.25f, false, alpha);
        part(skin, px, 1.9f, 12, 0, rot[5], -2, 0, -2, 4, 12, 4, 16, 48, 0, false, alpha);
        part(skin, px, 1.9f, 12, 0, rot[5], -2, 0, -2, 4, 12, 4, 0, 48, 0.25f, false, alpha);
        if (back == null || alpha < 1) return;
        if (back.elytra) {
            float wx = 0.2617994f + spread * 0.25f, wz = -0.2617994f - spread * 1.05f - flap * 0.35f;
            Matrix4f e = new Matrix4f(m).translate(0, 0, 0.125f).scale(1 / 16f);
            boxAt(back.tex, 64, 32, e, 5, 0, 0, new float[]{wx, 0, wz}, -10, 0, 0, 10, 20, 2, 22, 0, 1, false, 1);
            boxAt(back.tex, 64, 32, e, -5, 0, 0, new float[]{wx, 0, -wz}, 0, 0, 0, 10, 20, 2, 22, 0, 1, true, 1);
        } else {
            // the Sun Client wings: one flat piece each side from the shoulder blades, opening with the beat
            float open = 18 + 55 * spread + 30 * flap, lift = 14 + 10 * flap;
            for (int side = -1; side <= 1; side += 2) {
                Matrix4f g = new Matrix4f(px).translate(side * 0.6f, 2.6f, 2.55f);
                if (side < 0) g.scale(-1, 1, 1);
                g.rotateY((float) Math.toRadians(-open)).rotateZ((float) Math.toRadians(-lift));
                float L = 19, H = 17, top = -0.22f * H - 0.3f;
                float[][] p = {pt(g, 0, top, 0), pt(g, 0, top + H, 0), pt(g, L, top + H, 0), pt(g, L, top, 0)};
                faceBoth(back.tex, p, 1);
            }
        }
    }

    /** A flat piece seen from either side (wings). */
    private void faceBoth(ResourceLocation tex, float[][] p, float alpha) {
        float[] q = new float[8];
        float depth = 0;
        for (int i = 0; i < 4; i++) {
            float[] v = view(p[i][0], p[i][1], p[i][2]);
            if (v[2] > -0.05f) return;
            q[i * 2] = w / 2 + v[0] / -v[2] * f;
            q[i * 2 + 1] = h / 2 - v[1] / -v[2] * f;
            depth += -v[2];
        }
        faces.add(new Face(tex, q, 0, 0, 1, 1, depth / 4, (int) (alpha * 255) << 24 | 0xF2F2F2));
    }

    private static float[] pt(Matrix4f m, float x, float y, float z) {
        Vector3f v = m.transformPosition(new Vector3f(x, y, z));
        return new float[]{v.x, v.y, v.z};
    }

    private void part(ResourceLocation skin, Matrix4f px, float jx, float jy, float jz, float[] r, float x, float y, float z, float bw, float bh, float bd,
                      int u, int v, float grow, boolean mirror, float alpha) {
        boxAt(skin, 64, 64, px, jx, jy, jz, r, x, y, z, bw, bh, bd, u, v, grow, mirror, alpha);
    }

    /** A model box the way Minecraft maps a skin onto it: (u, v) is where its picture starts, w x h x d its size in pixels. */
    private void boxAt(ResourceLocation tex, int tw, int th, Matrix4f base, float jx, float jy, float jz, float[] r, float x, float y, float z,
                       float bw, float bh, float bd, int u, int v, float grow, boolean mirror, float alpha) {
        Matrix4f m = new Matrix4f(base).translate(jx, jy, jz).rotateZ(r[2]).rotateY(r[1]).rotateX(r[0]);
        float x0 = x - grow, y0 = y - grow, z0 = z - grow, x1 = x + bw + grow, y1 = y + bh + grow, z1 = z + bd + grow;
        if (mirror) { float t = x0; x0 = x1; x1 = t; }
        float[] v7 = pt(m, x0, y0, z0), v0 = pt(m, x1, y0, z0), v1 = pt(m, x1, y1, z0), v2 = pt(m, x0, y1, z0),
                v3 = pt(m, x0, y0, z1), v4 = pt(m, x1, y0, z1), v5 = pt(m, x1, y1, z1), v6 = pt(m, x0, y1, z1);
        float[] c = pt(m, (x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2);
        int W = (int) bw, H = (int) bh, D = (int) bd;
        quad(tex, tw, th, new float[][]{v4, v0, v1, v5}, c, u + D + W, v + D, u + D + W + D, v + D + H, mirror, alpha);
        quad(tex, tw, th, new float[][]{v7, v3, v6, v2}, c, u, v + D, u + D, v + D + H, mirror, alpha);
        quad(tex, tw, th, new float[][]{v4, v3, v7, v0}, c, u + D, v, u + D + W, v + D, mirror, alpha);
        quad(tex, tw, th, new float[][]{v1, v2, v6, v5}, c, u + D + W, v + D, u + D + W + W, v, mirror, alpha);
        quad(tex, tw, th, new float[][]{v0, v7, v2, v1}, c, u + D, v + D, u + D + W, v + D + H, mirror, alpha);
        quad(tex, tw, th, new float[][]{v3, v4, v5, v6}, c, u + D + W + D, v + D, u + D + W + D + W, v + D + H, mirror, alpha);
    }

    /** Minecraft's quad: its corners show (u2,v1) (u1,v1) (u1,v2) (u2,v2); our faces start at (u1, v1) and go round. */
    private void quad(ResourceLocation tex, int tw, int th, float[][] p, float[] c, float u1, float v1, float u2, float v2, boolean mirror, float alpha) {
        float e = 0.02f;
        float a = (u1 + (u2 > u1 ? e : -e)) / tw, b = (v1 + (v2 > v1 ? e : -e)) / th, a2 = (u2 - (u2 > u1 ? e : -e)) / tw, b2 = (v2 - (v2 > v1 ? e : -e)) / th;
        if (mirror) { float t = a; a = a2; a2 = t; }
        int tint = alpha < 1 ? 0xD8EBFF : 0xFFFFFF;
        face(tex, new float[][]{p[1], p[2], p[3], p[0]}, c, a, b, a2, b2, 1, alpha, tint);
    }

    // ------------------------------------------------------------------ out

    /** Sorts everything from far to near and hands it over, one batch per run of the same texture. */
    void end() {
        faces.sort((p, q) -> Float.compare(q.depth, p.depth));
        RenderUtil.Tex batch = null;
        ResourceLocation cur = null;
        for (Face x : faces) {
            if (x.tex != cur) { if (batch != null) batch.draw(); cur = x.tex; batch = new RenderUtil.Tex(cur); }
            batch.any(x.q, x.u0, x.v0, x.u1, x.v1, x.c);
        }
        if (batch != null) batch.draw();
        faces.clear();
    }

    // ------------------------------------------------------------------ the sheet

    private static void make() {
        NativeImage img = new NativeImage(CELLS * CELL, CELL, true);
        for (int t = 0; t < WOOL + 16; t++) {
            int[] p;
            if (t == GRASS_SIDE) {
                p = read("grass_block_side", 0xFFFFFF);
                int[] over = read("grass_block_side_overlay", GREEN);
                if (p != null && over != null) for (int i = 0; i < 256; i++) if (over[i] >>> 24 > 0) p[i] = 0xFF000000 | over[i];
            } else p = read(t >= WOOL ? DYES[t - WOOL] + "_wool" : FILES[t], t == GRASS_TOP ? GREEN : 0xFFFFFF);
            if (p == null) { p = new int[256]; java.util.Arrays.fill(p, 0xFFFF00FF); }
            for (int i = 0; i < 256; i++) img.setPixel(t * CELL + i % 16, i / 16, p[i] | 0xFF000000);
        }
        Minecraft.getInstance().getTextureManager().register(SHEET, new DynamicTexture(() -> "Sun Client minigame blocks", img));
    }

    /** A 16 x 16 block texture (bigger packs are thinned out, animated ones show their first frame), tinted. */
    private static int[] read(String name, int tint) {
        ResourceLocation id = ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png");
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
}
