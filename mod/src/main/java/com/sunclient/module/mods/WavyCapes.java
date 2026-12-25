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
        float seg = 16F / n;                                  // strip height in skin pixels
        float time = (p.ticksExisted + pt) * 0.18F * speed.getFloat() / 100F;
        // moving: bigger, faster ripples that grow toward the bottom; standing: a slow sway
        float motion = Math.min(1F, back / 40F + (float) Math.sqrt(dx * dx + dz * dz) * 4F);
        float amp = (1.2F + motion * 5.5F) * wave.getFloat() / 100F;
        float s = 0.0625F;
        for (int i = 0; i < n; i++) {
            float y0 = i * seg, y1 = y0 + seg;
            strip(y0, y1, s);
            GlStateManager.translate(0, seg * s, 0);
            float k = (i + 1) / (float) n;                    // the free end moves most
            GlStateManager.rotate(MathHelper.sin(time - i * 0.55F) * amp * k * 0.6F + motion * 1.2F, 1, 0, 0);
        }
        GlStateManager.popMatrix();
    }

    /** One strip of the cape box (x -5..5, z -1..0), drawn at local y 0..(y1 - y0), texture rows y0..y1. */
    private static void strip(float y0, float y1, float s) {
        float h = (y1 - y0) * s, x0 = -5 * s, x1 = 5 * s, zf = -1 * s, zb = 0;
        float v0 = (1 + y0) / 32F, v1 = (1 + y1) / 32F;
        Tessellator t = Tessellator.getInstance();
        WorldRenderer w = t.getWorldRenderer();
        w.begin(7, DefaultVertexFormats.POSITION_TEX_NORMAL);
        // outside (z = -1): u 1..11
        w.pos(x1, 0, zf).tex(1 / 64F, v0).normal(0, 0, -1).endVertex();
        w.pos(x0, 0, zf).tex(11 / 64F, v0).normal(0, 0, -1).endVertex();
        w.pos(x0, h, zf).tex(11 / 64F, v1).normal(0, 0, -1).endVertex();
        w.pos(x1, h, zf).tex(1 / 64F, v1).normal(0, 0, -1).endVertex();
        // inside (z = 0): u 12..22
        w.pos(x0, 0, zb).tex(12 / 64F, v0).normal(0, 0, 1).endVertex();
        w.pos(x1, 0, zb).tex(22 / 64F, v0).normal(0, 0, 1).endVertex();
        w.pos(x1, h, zb).tex(22 / 64F, v1).normal(0, 0, 1).endVertex();
        w.pos(x0, h, zb).tex(12 / 64F, v1).normal(0, 0, 1).endVertex();
        // edges: u 0..1 and 11..12
        w.pos(x1, 0, zb).tex(0, v0).normal(1, 0, 0).endVertex();
        w.pos(x1, 0, zf).tex(1 / 64F, v0).normal(1, 0, 0).endVertex();
        w.pos(x1, h, zf).tex(1 / 64F, v1).normal(1, 0, 0).endVertex();
        w.pos(x1, h, zb).tex(0, v1).normal(1, 0, 0).endVertex();
        w.pos(x0, 0, zf).tex(11 / 64F, v0).normal(-1, 0, 0).endVertex();
        w.pos(x0, 0, zb).tex(12 / 64F, v0).normal(-1, 0, 0).endVertex();
        w.pos(x0, h, zb).tex(12 / 64F, v1).normal(-1, 0, 0).endVertex();
        w.pos(x0, h, zf).tex(11 / 64F, v1).normal(-1, 0, 0).endVertex();
        t.draw();
    }
}
