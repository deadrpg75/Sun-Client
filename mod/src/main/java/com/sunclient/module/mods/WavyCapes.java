package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.NumberSetting;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.MathHelper;
import net.minecraft.util.ResourceLocation;

/**
 * Wavy Capes: the cape is drawn as a chain of thin strips instead of one stiff box. Each strip bends a little from
 * the one above it, so the cape ripples while you run and sways gently while you stand. Same cape texture layout
 * as vanilla (64x32: outside face at 1,1, inside at 12,1, 10x16 pixels).
 */
public class WavyCapes extends Module {
    public static WavyCapes INSTANCE;
    public final NumberSetting segments = add(new NumberSetting("Smoothness", 16, 4, 32, 1, ""));
    public final NumberSetting wave = add(new NumberSetting("Wave strength", 100, 0, 200, 10, "%"));
    public final NumberSetting speed = add(new NumberSetting("Wave speed", 100, 25, 200, 5, "%"));

    public WavyCapes() {
        super("Wavy Capes", "Capes that flow and ripple", Category.MODS, true);
        withId("wavy_capes");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }

    /** Replaces LayerCape.doRenderLayer: same visibility rules and base swing as vanilla, then the strips. */
    public void render(AbstractClientPlayer p, float pt) {
        if (!p.hasPlayerInfo() || p.isInvisible() || !p.isWearing(net.minecraft.entity.player.EnumPlayerModelParts.CAPE)) return;
        ResourceLocation tex = p.getLocationCape();
        if (tex == null) return;
        GlStateManager.color(1, 1, 1, 1);
        mc.getTextureManager().bindTexture(tex);
        GlStateManager.pushMatrix();
        GlStateManager.translate(0.0F, 0.0F, 0.125F + com.sunclient.cosmetic.LayerCosmetics.capeOut(p));
        // vanilla's cape swing: how far behind the body the cape trails, from the chasing position
        double dx = p.prevChasingPosX + (p.chasingPosX - p.prevChasingPosX) * pt - (p.prevPosX + (p.posX - p.prevPosX) * pt);
        double dy = p.prevChasingPosY + (p.chasingPosY - p.prevChasingPosY) * pt - (p.prevPosY + (p.posY - p.prevPosY) * pt);
        double dz = p.prevChasingPosZ + (p.chasingPosZ - p.prevChasingPosZ) * pt - (p.prevPosZ + (p.posZ - p.prevPosZ) * pt);
        float yaw = p.prevRenderYawOffset + (p.renderYawOffset - p.prevRenderYawOffset) * pt;
        double sin = MathHelper.sin(yaw * (float) Math.PI / 180F), cos = -MathHelper.cos(yaw * (float) Math.PI / 180F);
        float lift = MathHelper.clamp_float((float) dy * 10F, -6F, 32F);
        float back = (float) (dx * sin + dz * cos) * 100F;
        float side = (float) (dx * cos - dz * sin) * 100F;
        if (back < 0) back = 0;
        float bob = p.prevCameraYaw + (p.cameraYaw - p.prevCameraYaw) * pt;
        float walked = p.prevDistanceWalkedModified + (p.distanceWalkedModified - p.prevDistanceWalkedModified) * pt;
        lift += MathHelper.sin(walked * 6F) * 32F * bob;
        if (p.isSneaking()) { lift += 25F; GlStateManager.translate(0.0F, 0.142F, -0.0178F); }
        GlStateManager.rotate(6F + back / 2F + lift, 1, 0, 0);
        GlStateManager.rotate(side / 2F, 0, 0, 1);
        GlStateManager.rotate(-side / 2F, 0, 1, 0);
        GlStateManager.rotate(180F, 0, 1, 0);

        int n = Math.max(4, Math.round(segments.getFloat()));
        float time = (p.ticksExisted + pt) * 0.18F * speed.getFloat() / 100F;
        // moving: bigger, faster ripples that grow toward the bottom; standing: a slow sway
        float motion = Math.min(1F, back / 40F + (float) Math.sqrt(dx * dx + dz * dz) * 4F);
        float amp = (1.2F + motion * 5.5F) * wave.getFloat() / 100F;
        mesh(rings(n, time, motion, amp));
        GlStateManager.popMatrix();
    }

    /**
     * The bend, worked out before drawing: rings of corners down the cape that neighbouring pieces share, so nothing opens.
     * Per ring: y and z of the inside edge, y and z of the outside edge, y and z of the outward direction (blocks).
     */
    private static float[][] rings(int n, float time, float motion, float amp) {
        float s = 0.0625F, seg = 16F / n * s, y = 0, z = 0, angle = 0;
        float[][] r = new float[n + 1][];
        for (int i = 0; i <= n; i++) {
            float next = angle;                               // the free end moves most
            if (i > 0 && i < n) next += (float) Math.toRadians(MathHelper.sin(time - (i - 1) * 0.55F) * amp * i / n * 0.6F + motion * 1.2F);
            float mid = (angle + next) / 2, oy = (float) Math.sin(mid), oz = -(float) Math.cos(mid);
            r[i] = new float[]{y, z, y + oy * s, z + oz * s, oy, oz};
            y += (float) Math.cos(next) * seg;
            z += (float) Math.sin(next) * seg;
            angle = next;
        }
        return r;
    }

    /** The whole cape in one go: outside, inside, both edges, top and bottom. */
    private static void mesh(float[][] r) {
        float x0 = -5 / 16F, x1 = 5 / 16F, u = 1 / 64F;
        int n = r.length - 1;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(7, DefaultVertexFormats.POSITION_TEX_NORMAL);
        for (int i = 0; i < n; i++) {
            float[] a = r[i], b = r[i + 1];
            float v0 = (1 + 16F * i / n) / 32F, v1 = (1 + 16F * (i + 1) / n) / 32F;
            // outside: u 1..11
            w.pos(x1, a[2], a[3]).tex(u, v0).normal(0, a[4], a[5]).endVertex();
            w.pos(x0, a[2], a[3]).tex(11 * u, v0).normal(0, a[4], a[5]).endVertex();
            w.pos(x0, b[2], b[3]).tex(11 * u, v1).normal(0, b[4], b[5]).endVertex();
            w.pos(x1, b[2], b[3]).tex(u, v1).normal(0, b[4], b[5]).endVertex();
            // inside: u 12..22
            w.pos(x0, a[0], a[1]).tex(12 * u, v0).normal(0, -a[4], -a[5]).endVertex();
            w.pos(x1, a[0], a[1]).tex(22 * u, v0).normal(0, -a[4], -a[5]).endVertex();
            w.pos(x1, b[0], b[1]).tex(22 * u, v1).normal(0, -b[4], -b[5]).endVertex();
            w.pos(x0, b[0], b[1]).tex(12 * u, v1).normal(0, -b[4], -b[5]).endVertex();
            // edges: u 0..1 and 11..12
            w.pos(x1, a[0], a[1]).tex(0, v0).normal(1, 0, 0).endVertex();
            w.pos(x1, a[2], a[3]).tex(u, v0).normal(1, 0, 0).endVertex();
            w.pos(x1, b[2], b[3]).tex(u, v1).normal(1, 0, 0).endVertex();
            w.pos(x1, b[0], b[1]).tex(0, v1).normal(1, 0, 0).endVertex();
            w.pos(x0, a[2], a[3]).tex(11 * u, v0).normal(-1, 0, 0).endVertex();
            w.pos(x0, a[0], a[1]).tex(12 * u, v0).normal(-1, 0, 0).endVertex();
            w.pos(x0, b[0], b[1]).tex(12 * u, v1).normal(-1, 0, 0).endVertex();
            w.pos(x0, b[2], b[3]).tex(11 * u, v1).normal(-1, 0, 0).endVertex();
        }
        // top and bottom: the texture's top row, u 1..11 and 11..21
        float[] a = r[0], e = r[n];
        w.pos(x1, a[0], a[1]).tex(u, 0).normal(0, -1, 0).endVertex();
        w.pos(x0, a[0], a[1]).tex(11 * u, 0).normal(0, -1, 0).endVertex();
        w.pos(x0, a[2], a[3]).tex(11 * u, 1 / 32F).normal(0, -1, 0).endVertex();
        w.pos(x1, a[2], a[3]).tex(u, 1 / 32F).normal(0, -1, 0).endVertex();
        w.pos(x1, e[2], e[3]).tex(11 * u, 0).normal(0, -e[5], e[4]).endVertex();
        w.pos(x0, e[2], e[3]).tex(21 * u, 0).normal(0, -e[5], e[4]).endVertex();
        w.pos(x0, e[0], e[1]).tex(21 * u, 1 / 32F).normal(0, -e[5], e[4]).endVertex();
        w.pos(x1, e[0], e[1]).tex(11 * u, 1 / 32F).normal(0, -e[5], e[4]).endVertex();
        t.draw();
    }
}
