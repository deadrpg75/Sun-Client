package com.sunclient.ui;

import net.minecraft.resources.ResourceLocation;

import java.util.Random;

/**
 * The ground of the lobby: rows of grass blocks in perspective with fallen petals, tall grass and flowers, as on 1.8.9.
 * Everything is worked out as GUI quads (nearest row last), so it lies between the photo and the players.
 */
final class Meadow {
    /** The camera, in blocks from where you stand: how high and how far away. */
    static final float EYE = 2.1f, DIST = 9f;
    private static final int BACK = -4, SPLIT = 4;

    private String key = "";
    private final RenderUtil.Tex top = new RenderUtil.Tex(block("grass_block_top"));
    private final RenderUtil.Tex[] plants = {new RenderUtil.Tex(block("short_grass")), new RenderUtil.Tex(block("pink_tulip")),
            new RenderUtil.Tex(block("oxeye_daisy")), new RenderUtil.Tex(block("allium"))};
    private float[] petals = new float[0];
    private int[] petalColours = new int[0];

    private float cx, feet, px;

    private static ResourceLocation block(String name) { return ResourceLocation.withDefaultNamespace("textures/block/" + name + ".png"); }

    /** Draws it with you standing at (cx, feet) and one block measuring {@code px} there. */
    void draw(float w, float h, float cx, float feet, float px) {
        String k = w + "x" + h + "/" + cx + "/" + feet + "/" + px + Theme.LIGHT + Scenery.index();
        if (!k.equals(key)) { key = k; this.cx = cx; this.feet = feet; this.px = px; build(w, h); }
        top.draw();
        RenderUtil.quads(petals, petalColours);
        for (RenderUtil.Tex p : plants) p.draw();
    }

    private float scale(float z) { return px * DIST / (DIST - z); }
    private float sx(float x, float z) { return cx + x * scale(z); }
    private float sy(float z) { return feet - EYE * px + EYE * scale(z); }

    private void build(float w, float h) {
        top.clear();
        for (RenderUtil.Tex p : plants) p.clear();
        float[] l = light();
        Random r = new Random(1201);
        float front = BACK;
        while (front < DIST - 1.5f && sy(front) < h) front++;
        for (int z = BACK; z < front; z++) {
            int reach = (int) Math.ceil(Math.max(cx, w - cx) / scale(z)) + 1;
            for (int x = -reach; x < reach; x++) {
                float shade = 0.94f + 0.06f * r.nextFloat();
                int c = colour(Theme.LIGHT ? 0xA6D672 : 0x8CBF5C, l, shade);
                for (int i = 0; i < SPLIT; i++) for (int j = 0; j < SPLIT; j++) {
                    float x0 = x + i / (float) SPLIT, x1 = x + (i + 1f) / SPLIT, z0 = z + j / (float) SPLIT, z1 = z + (j + 1f) / SPLIT;
                    top.quad(sx(x0, z0), sy(z0), sx(x0, z1), sy(z1), sx(x1, z1), sy(z1), sx(x1, z0), sy(z0),
                            i / (float) SPLIT, j / (float) SPLIT, (i + 1f) / SPLIT, (j + 1f) / SPLIT, c);
                }
            }
        }
        // plants behind and beside the people, none in front of them
        for (int z = BACK; z < 0; z++) {
            int reach = (int) Math.ceil(Math.max(cx, w - cx) / scale(z)) + 1;
            for (int x = -reach; x < reach; x++) {
                float roll = r.nextFloat(), px = x + 0.5f + (r.nextFloat() - 0.5f) * 0.4f, pz = z + 0.5f + (r.nextFloat() - 0.5f) * 0.4f;
                if (Math.abs(px) < 1.6f || roll > 0.30f) continue;
                int kind = roll < 0.22f ? 0 : roll < 0.25f ? 1 : roll < 0.275f ? 2 : 3;
                float s = scale(pz) * 0.9f, x0 = sx(px, pz) - s / 2, y1 = sy(pz) + 1, y0 = y1 - s;
                plants[kind].quad(x0, y0, x0, y1, x0 + s, y1, x0 + s, y0, 0, 0, 1, 1, colour(kind == 0 ? Theme.LIGHT ? 0xA6D672 : 0x8CBF5C : 0xFFFFFF, l, 0.97f));
            }
        }
        int n = 900;
        petals = new float[n * 8];
        petalColours = new int[n * 4];
        for (int i = 0; i < n; i++) {
            float z = BACK + r.nextFloat() * (front - BACK - 0.1f), half = Math.max(cx, w - cx) / scale(z);
            float x = (r.nextFloat() * 2 - 1) * half, s = 0.04f + r.nextFloat() * 0.05f;
            int c = colour(((240 + r.nextInt(15)) << 16) | ((150 + r.nextInt(50)) << 8) | (190 + r.nextInt(40)), l, 1);
            float[] q = {sx(x, z), sy(z), sx(x, z + s), sy(z + s), sx(x + s * 1.3f, z + s), sy(z + s), sx(x + s * 1.3f, z), sy(z)};
            System.arraycopy(q, 0, petals, i * 8, 8);
            for (int j = 0; j < 4; j++) petalColours[i * 4 + j] = c;
        }
    }

    /** The light of the photo behind: warm morning, golden hour, dusk or blue hour. */
    private static float[] light() {
        int v = Scenery.index();
        if (Theme.LIGHT) return v == 2 ? new float[]{0.95f, 0.93f, 0.97f} : new float[]{1f, 0.97f, 0.92f};
        return v == 0 ? new float[]{0.92f, 0.74f, 0.62f} : v == 1 ? new float[]{0.72f, 0.6f, 0.64f} : new float[]{0.5f, 0.54f, 0.72f};
    }

    private static int colour(int rgb, float[] l, float k) {
        return 0xFF000000 | (int) (((rgb >> 16) & 255) * l[0] * k) << 16 | (int) (((rgb >> 8) & 255) * l[1] * k) << 8 | (int) ((rgb & 255) * l[2] * k);
    }
}
