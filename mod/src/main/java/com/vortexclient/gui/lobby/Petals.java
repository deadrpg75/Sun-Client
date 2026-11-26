package com.vortexclient.gui.lobby;

import com.vortexclient.gui.Theme;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import org.lwjgl.opengl.GL11;

import java.util.Random;

/**
 * Cherry blossoms over the lobby (under every button): a canopy of blossom clusters hanging from the top edge,
 * gently swaying, and petals that come off it and fall to the bottom of the screen, drifting in the wind,
 * swinging side to side and tumbling (each petal flips as it turns, so it catches the light).
 */
public final class Petals {
    private static final int COUNT = 46;
    private final float[][] p = new float[COUNT][];   // x, y, vx, vy, phase, spin, spinSpeed, size, shade, depth
    private final Random rnd = new Random(42);
    private final float[][] clusters;
    private long last;

    public Petals() {
        for (int i = 0; i < COUNT; i++) p[i] = spawn(true);
        Random r = new Random(9);
        clusters = new float[30][];
        for (int i = 0; i < clusters.length; i++)
            clusters[i] = new float[]{r.nextFloat(), r.nextFloat() * 0.6f, 0.5f + r.nextFloat(), r.nextFloat() * 6.28f, r.nextInt(3)};
    }

    private float[] spawn(boolean anywhere) {
        float depth = 0.55f + rnd.nextFloat() * 0.45f;           // far petals are smaller, slower and fainter
        return new float[]{rnd.nextFloat() * 1.1f - 0.05f, anywhere ? rnd.nextFloat() : -0.05f - rnd.nextFloat() * 0.3f,
                0.012f + rnd.nextFloat() * 0.02f, (0.05f + rnd.nextFloat() * 0.04f) * depth, rnd.nextFloat() * 6.28f,
                rnd.nextFloat() * 6.28f, 1.5f + rnd.nextFloat() * 2.5f, (2.2f + rnd.nextFloat() * 2.2f) * depth, rnd.nextFloat(), depth};
    }

    /** The canopy along the top edge (w x h GUI units). */
    public void drawCanopy(float w, float h) {
        float t = (System.currentTimeMillis() % 3600000L) / 1000f;
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.disableAlpha();
        GlStateManager.shadeModel(GL11.GL_SMOOTH);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        // blossom clusters: blocky, like cherry leaves, hanging off the top
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        float unit = Math.max(3f, h * 0.012f);
        for (float[] c : clusters) {
            float sway = (float) Math.sin(t * 0.7f + c[3]) * unit * 0.5f;
            float cx = c[0] * w + sway, cy = -unit * 2 + c[1] * unit * 6;
            int cells = (int) (6 + c[2] * 8);
            Random r = new Random((long) (c[3] * 1000));
            for (int k = 0; k < cells; k++) {
                float ox = (r.nextFloat() - 0.5f) * unit * 7 * c[2], oy = r.nextFloat() * unit * 4 * c[2];
                float sz = unit * (0.9f + r.nextFloat() * 0.8f);
                int[] col = shade(r.nextFloat(), Theme.LIGHT);
                int a = 235;
                float x0 = cx + ox, y0 = cy + oy;
                wr.pos(x0, y0 + sz, 0).color(col[0], col[1], col[2], a).endVertex();
                wr.pos(x0 + sz, y0 + sz, 0).color(col[0], col[1], col[2], a).endVertex();
                wr.pos(x0 + sz, y0, 0).color(col[0], col[1], col[2], a).endVertex();
                wr.pos(x0, y0, 0).color(col[0], col[1], col[2], a).endVertex();
            }
        }
        tess.draw();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
    }

    /** Falling petals over the whole screen. */
    public void drawFalling(float w, float h) {
        long now = System.currentTimeMillis();
        float dt = last == 0 ? 0 : Math.min(0.05f, (now - last) / 1000f);
        last = now;
        float t = now / 1000f;
        GlStateManager.disableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < COUNT; i++) {
            float[] q = p[i];
            float gust = 0.6f + 0.4f * (float) Math.sin(t * 0.3f + i);
            q[4] += dt * 1.6f;
            q[5] += dt * q[6];
            q[0] += (q[2] * gust + (float) Math.sin(q[4]) * 0.025f) * dt;     // drift + side-to-side swing
            q[1] += q[3] * dt * (0.85f + 0.3f * (float) Math.cos(q[4] * 2));    // flutter: slower at the swing's ends
            if (q[1] > 1.05f || q[0] > 1.1f) { p[i] = spawn(false); continue; }
            float x = q[0] * w, y = q[1] * h, s = q[7];
            float flip = (float) Math.cos(q[5]);               // tumbling: the petal's width shrinks as it turns
            float rot = q[4] * 0.6f + i;
            int[] col = shade(q[8], Theme.LIGHT);
            float lit = 0.75f + 0.25f * Math.abs(flip);
            int a = (int) (215 * q[9]);
            float cw = s * (0.35f + 0.65f * Math.abs(flip)), ch = s * 0.62f;
            float c = (float) Math.cos(rot), sn = (float) Math.sin(rot);
            float[][] pts = {{-cw, -ch * 0.6f}, {cw, -ch}, {cw * 0.8f, ch}, {-cw * 0.9f, ch * 0.8f}};
            for (float[] v : pts) {
                float vx = x + v[0] * c - v[1] * sn, vy = y + v[0] * sn + v[1] * c;
                wr.pos(vx, vy, 0).color((int) (col[0] * lit), (int) (col[1] * lit), (int) (col[2] * lit), a).endVertex();
            }
        }
        tess.draw();
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
    }

    private static int[] shade(float k, boolean light) {
        int r = 255, g = (int) (160 + 60 * k), b = (int) (195 + 40 * k);
        if (!light) { r = (int) (r * 0.85f); g = (int) (g * 0.7f); b = (int) (b * 0.78f); }
        return new int[]{r, g, b};
    }
}
