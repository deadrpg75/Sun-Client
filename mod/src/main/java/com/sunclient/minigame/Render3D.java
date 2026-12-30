package com.sunclient.minigame;

import com.sunclient.gui.lobby.Wings;
import com.sunclient.util.SkinManager;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.util.glu.Project;

/** A tiny 3D toolkit for the minigames: a perspective camera, real Minecraft blocks and your player model. */
final class Render3D {
    private Render3D() {}

    private static final Minecraft mc = Minecraft.getMinecraft();
    private static ModelPlayer wide, slim;
    private static Wings wings;

    /** Perspective camera at (x, y, z) looking along -z, turned by yaw (around Y) and pitch (down = positive). */
    static void begin(float fov, float x, float y, float z, float yaw, float pitch) {
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        Project.gluPerspective(fov, mc.displayWidth / (float) Math.max(1, mc.displayHeight), 0.05f, 200f);
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.pushMatrix();
        GlStateManager.loadIdentity();
        GlStateManager.rotate(pitch, 1, 0, 0);
        GlStateManager.rotate(yaw, 0, 1, 0);
        GlStateManager.translate(-x, -y, -z);
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.depthFunc(515);
        GlStateManager.clear(GL11.GL_DEPTH_BUFFER_BIT);
        GlStateManager.disableLighting();
        GlStateManager.disableFog();
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(516, 0.1f);
        GlStateManager.disableBlend();
        GlStateManager.color(1, 1, 1, 1);
        lightmap(false);
    }

    /**
     * The world's lightmap texture unit stays switched on after the world draws; left on, it multiplies the skin
     * and blocks by whatever lightmap coordinate was last used (a dark or patchy player). Through GlStateManager
     * so its texture cache stays right.
     */
    private static void lightmap(boolean on) {
        GlStateManager.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        if (on) GlStateManager.enableTexture2D(); else GlStateManager.disableTexture2D();
        GlStateManager.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.enableTexture2D();
    }

    static void end() {
        GlStateManager.matrixMode(GL11.GL_PROJECTION);
        GlStateManager.popMatrix();
        GlStateManager.matrixMode(GL11.GL_MODELVIEW);
        GlStateManager.popMatrix();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.disableLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.enableCull();
        GlStateManager.shadeModel(GL11.GL_FLAT);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableTexture2D();
    }

    /** One block filling (x, y, z) to (x + 1, y + 1, z + 1). */
    static void block(IBlockState state, float x, float y, float z, float brightness) {
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        // renderBlockBrightness turns the block a quarter around this corner, which would draw it one block behind
        GlStateManager.rotate(-90, 0, 1, 0);
        mc.getBlockRendererDispatcher().renderBlockBrightness(state, brightness);
        GlStateManager.popMatrix();
    }

    /** A flat horizontal quad with a block texture repeated (for long tracks and sky). */
    static void plane(String sprite, float x0, float z0, float x1, float z1, float y, float repeat, int shade) {
        mc.getTextureManager().bindTexture(TextureMap.locationBlocksTexture);
        TextureAtlasSprite s = mc.getTextureMapBlocks().getAtlasSprite(sprite);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        int nx = Math.max(1, Math.round(Math.abs(x1 - x0) / repeat)), nz = Math.max(1, Math.round(Math.abs(z1 - z0) / repeat));
        float sx = (x1 - x0) / nx, sz = (z1 - z0) / nz;
        for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) {
            float a = x0 + i * sx, b = z0 + k * sz;
            wr.pos(a, y, b + sz).tex(s.getMinU(), s.getMaxV()).color(shade, shade, shade, 255).endVertex();
            wr.pos(a + sx, y, b + sz).tex(s.getMaxU(), s.getMaxV()).color(shade, shade, shade, 255).endVertex();
            wr.pos(a + sx, y, b).tex(s.getMaxU(), s.getMinV()).color(shade, shade, shade, 255).endVertex();
            wr.pos(a, y, b).tex(s.getMinU(), s.getMinV()).color(shade, shade, shade, 255).endVertex();
        }
        tess.draw();
    }

    private static final ResourceLocation EXPLOSION = new ResourceLocation("textures/entity/explosion.png"),
            PARTICLES = new ResourceLocation("textures/particle/particles.png");

    /** An explosion with Minecraft's own pictures, each one facing the camera ({@code pitch} = how far it looks down). */
    static void blast(Blast blast, float pitch) {
        float uy = (float) Math.cos(Math.toRadians(pitch)), uz = -(float) Math.sin(Math.toRadians(pitch));
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.disableCull();
        TextureAtlasSprite tnt = mc.getTextureMapBlocks().getAtlasSprite("minecraft:blocks/tnt_side");
        for (int kind : new int[]{Blast.CHIP, Blast.SMOKE, Blast.PUFF}) {
            mc.getTextureManager().bindTexture(kind == Blast.CHIP ? TextureMap.locationBlocksTexture : kind == Blast.SMOKE ? PARTICLES : EXPLOSION);
            GlStateManager.depthMask(kind == Blast.CHIP);
            Tessellator tess = Tessellator.getInstance();
            WorldRenderer wr = tess.getWorldRenderer();
            wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
            for (Blast.Bit b : blast.bits) {
                if (b.kind != kind || !blast.on(b)) continue;
                float u0, v0, u1, v1;
                if (kind == Blast.CHIP) {
                    u0 = tnt.getInterpolatedU(b.u * 16); u1 = tnt.getInterpolatedU(b.u * 16 + 4);
                    v0 = tnt.getInterpolatedV(b.v * 16); v1 = tnt.getInterpolatedV(b.v * 16 + 4);
                } else if (kind == Blast.SMOKE) {
                    int f = 7 - Math.min(7, (int) (b.age * 8));
                    u0 = f / 16f; u1 = u0 + 1 / 16f; v0 = 0; v1 = 1 / 16f;
                } else {
                    int f = Math.min(15, (int) (b.age * 16));
                    u0 = f % 4 / 4f; u1 = u0 + 0.25f; v0 = f / 4 / 4f; v1 = v0 + 0.25f;
                }
                float h = b.size / 2, c = (float) Math.cos(b.turn) * h, s = (float) Math.sin(b.turn) * h;
                int r = b.colour >> 16 & 255, g = b.colour >> 8 & 255, bl = b.colour & 255, a = (int) (b.alpha * 255);
                float[] q = {-c + s, -s - c, c + s, s - c, c - s, s + c, -c - s, -s + c};     // bottom left, bottom right, top right, top left
                for (int i = 0; i < 4; i++) {
                    float x = q[i * 2], y = q[i * 2 + 1];
                    wr.pos(b.x + x, b.y + y * uy, b.z + y * uz).tex(i == 0 || i == 3 ? u0 : u1, i < 2 ? v1 : v0).color(r, g, bl, a).endVertex();
                }
            }
            tess.draw();
        }
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
    }

    /**
     * Your player model, feet at (x, y, z), facing yaw (0 = toward +z). {@code bodyPitch} tips the whole body
     * forward (flying). {@code run} is the walk-cycle phase (radians, -1 = still); {@code slide} 0..1 crouches low;
     * {@code wingsSpread} &lt; 0 = no wings.
     */
    static void player(float x, float y, float z, float yaw, float bodyPitch, float run, float slide, float wingsSpread, float flap) {
        player(x, y, z, yaw, bodyPitch, run, slide, wingsSpread, flap, SkinManager.skin(), SkinManager.slim(), 1f);
    }

    /** Someone's player model ({@code skin}, slim arms) at {@code alpha}: below 1 it's a see-through ghost. */
    static void player(float x, float y, float z, float yaw, float bodyPitch, float run, float slide, float wingsSpread, float flap,
                       net.minecraft.util.ResourceLocation skin, boolean slimArms, float alpha) {
        if (wide == null) { wide = new ModelPlayer(0f, false); slim = new ModelPlayer(0f, true); wings = new Wings(); }
        ModelPlayer m = slimArms ? slim : wide;
        for (ModelRenderer r : new ModelRenderer[]{m.bipedHead, m.bipedBody, m.bipedRightArm, m.bipedLeftArm, m.bipedRightLeg, m.bipedLeftLeg,
                m.bipedHeadwear, m.bipedBodyWear, m.bipedRightArmwear, m.bipedLeftArmwear, m.bipedRightLegwear, m.bipedLeftLegwear}) {
            r.rotateAngleX = r.rotateAngleY = r.rotateAngleZ = 0;
            r.showModel = true;
            r.isHidden = false;
        }
        m.isChild = false;
        m.isSneak = false;
        boolean thin = m == slim;
        m.bipedHead.setRotationPoint(0, 0, 0);
        m.bipedBody.setRotationPoint(0, 0, 0);
        m.bipedRightArm.setRotationPoint(-5, thin ? 2.5f : 2, 0);
        m.bipedLeftArm.setRotationPoint(5, thin ? 2.5f : 2, 0);
        m.bipedRightLeg.setRotationPoint(-1.9f, 12, 0);
        m.bipedLeftLeg.setRotationPoint(1.9f, 12, 0);
        if (run >= 0) {
            float s = (float) Math.sin(run), amp = 1.1f;
            m.bipedRightArm.rotateAngleX = s * amp * 0.8f;
            m.bipedLeftArm.rotateAngleX = -s * amp * 0.8f;
            m.bipedRightLeg.rotateAngleX = -s * amp;
            m.bipedLeftLeg.rotateAngleX = s * amp;
        }
        if (bodyPitch > 30) {                          // gliding: arms back along the body, legs together
            m.bipedRightArm.rotateAngleZ = 0.35f; m.bipedLeftArm.rotateAngleZ = -0.35f;
            m.bipedRightArm.rotateAngleX = 0.2f; m.bipedLeftArm.rotateAngleX = 0.2f;
            m.bipedHead.rotateAngleX = (float) -Math.toRadians(Math.min(85, bodyPitch));   // eyes on where you fly, however steep
        }
        if (slide > 0) {                                // sliding under bars: sitting back, legs forward
            m.bipedRightLeg.rotateAngleX = -1.4f * slide; m.bipedLeftLeg.rotateAngleX = -1.3f * slide;
            m.bipedRightArm.rotateAngleX = -0.6f * slide; m.bipedLeftArm.rotateAngleX = -0.6f * slide;
        }
        ModelBase.copyModelAngles(m.bipedRightArm, m.bipedRightArmwear);
        ModelBase.copyModelAngles(m.bipedLeftArm, m.bipedLeftArmwear);
        ModelBase.copyModelAngles(m.bipedRightLeg, m.bipedRightLegwear);
        ModelBase.copyModelAngles(m.bipedLeftLeg, m.bipedLeftLegwear);
        ModelBase.copyModelAngles(m.bipedBody, m.bipedBodyWear);
        ModelBase.copyModelAngles(m.bipedHead, m.bipedHeadwear);

        RenderHelper.enableStandardItemLighting();
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        GlStateManager.rotate(180 - yaw, 0, 1, 0);
        if (slide > 0) GlStateManager.translate(0, -0.55f * slide, 0);
        if (bodyPitch != 0) {
            GlStateManager.translate(0, 0.9f, 0);
            GlStateManager.rotate(-bodyPitch, 1, 0, 0);   // the model faces -z here, so forward is a negative turn
            GlStateManager.translate(0, -0.9f, 0);
        }
        GlStateManager.enableRescaleNormal();
        GlStateManager.scale(-1, -1, 1);
        GlStateManager.scale(0.9375f, 0.9375f, 0.9375f);
        GlStateManager.translate(0, -1.501f, 0);
        GlStateManager.enableAlpha();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        boolean ghost = alpha < 1;
        if (ghost) {                                    // ghosts: see-through, a little pale, never hide what's behind
            GlStateManager.depthMask(false);
            GlStateManager.color(0.85f, 0.92f, 1f, alpha);
        } else GlStateManager.color(1, 1, 1, 1);
        GlStateManager.disableCull();
        mc.getTextureManager().bindTexture(skin);
        float sc = 0.0625f;
        for (ModelRenderer part : new ModelRenderer[]{m.bipedHead, m.bipedBody, m.bipedRightArm, m.bipedLeftArm,
                m.bipedRightLeg, m.bipedLeftLeg, m.bipedHeadwear, m.bipedBodyWear, m.bipedRightArmwear,
                m.bipedLeftArmwear, m.bipedRightLegwear, m.bipedLeftLegwear}) {
            part.render(sc);
        }
        if (wingsSpread >= 0 && !ghost) {
            com.sunclient.cosmetic.Cosmetic own = Wingset.current();
            if (own == null) wings.render(sc, wingsSpread, flap);
            else ownWings(own, sc, wingsSpread, flap);
        }
        if (ghost) GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        GlStateManager.color(1, 1, 1, 1);
    }

    /** Wings you own instead of the elytra: one flat piece each side from the shoulder blades, opening with the beat. */
    private static void ownWings(com.sunclient.cosmetic.Cosmetic c, float sc, float spread, float flap) {
        com.sunclient.cosmetic.Art.bindWing(c);
        float open = 18 + 55 * spread + 30 * flap, lift = 14 + 10 * flap, L = 19, H = 17, top = -0.22f * H - 0.3f;
        GlStateManager.enableBlend();
        GlStateManager.color(1, 1, 1, 1);
        for (int side = -1; side <= 1; side += 2) {
            GlStateManager.pushMatrix();
            GlStateManager.translate(side * 0.6f * sc, 2.6f * sc, 2.55f * sc);
            if (side < 0) GlStateManager.scale(-1, 1, 1);
            GlStateManager.rotate(-open, 0, 1, 0);
            GlStateManager.rotate(-lift, 0, 0, 1);
            Tessellator tess = Tessellator.getInstance();
            WorldRenderer wr = tess.getWorldRenderer();
            wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            wr.pos(0, top * sc, 0).tex(0, 0).endVertex();
            wr.pos(0, (top + H) * sc, 0).tex(0, 1).endVertex();
            wr.pos(L * sc, (top + H) * sc, 0).tex(1, 1).endVertex();
            wr.pos(L * sc, top * sc, 0).tex(1, 0).endVertex();
            tess.draw();
            GlStateManager.popMatrix();
        }
    }
}
