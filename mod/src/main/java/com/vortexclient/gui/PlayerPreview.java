package com.vortexclient.gui;

import com.vortexclient.emote.Emote;
import com.vortexclient.util.SkinManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.RenderHelper;

/** Your skin as a lit 3D model in a menu: relaxed idle pose, head following a point, or playing an emote. */
public final class PlayerPreview {
    private PlayerPreview() {}

    private static ModelPlayer wide, slim;

    /**
     * Feet at (cx, feetY), {@code height} GUI units tall, turned by {@code yaw} degrees. The head turns a further
     * headYaw / headPitch (degrees). {@code emote} (or null) plays at {@code t} seconds, looping.
     */
    public static void draw(float cx, float feetY, float height, float yaw, float headYaw, float headPitch, Emote emote, float t) {
        Minecraft mc = Minecraft.getMinecraft();
        if (wide == null) { wide = new ModelPlayer(0f, false); slim = new ModelPlayer(0f, true); }
        ModelPlayer m = SkinManager.slim() ? slim : wide;
        pose(m, headYaw, headPitch, emote, t);
        mc.getTextureManager().bindTexture(SkinManager.skin());

        float scale = height / 2.0f;    // the model is about 2 blocks tall with the hat layer
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);        // text drawing can leave depth writes off: then back faces win
        GlStateManager.depthFunc(515);
        GlStateManager.clear(256);      // depth only: earlier GUI quads must not hide parts of the model
        GlStateManager.enableColorMaterial();
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, feetY, 150);
        GlStateManager.scale(-scale, scale, scale);
        GlStateManager.rotate(180, 0, 0, 1);
        GlStateManager.rotate(135, 0, 1, 0);
        RenderHelper.enableStandardItemLighting();
        GlStateManager.rotate(-135, 0, 1, 0);
        GlStateManager.rotate(-6, 1, 0, 0);
        GlStateManager.rotate(180 + yaw, 0, 1, 0);
        GlStateManager.scale(-1, -1, 1);
        GlStateManager.translate(0, -1.501f, 0);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.enableAlpha();
        GlStateManager.disableCull();
        float s = 0.0625f;
        for (ModelRenderer part : new ModelRenderer[]{m.bipedHead, m.bipedBody, m.bipedRightArm, m.bipedLeftArm,
                m.bipedRightLeg, m.bipedLeftLeg, m.bipedHeadwear, m.bipedBodyWear, m.bipedRightArmwear,
                m.bipedLeftArmwear, m.bipedRightLegwear, m.bipedLeftLegwear}) {
            part.render(s);
        }
        GlStateManager.enableCull();
        GlStateManager.popMatrix();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.disableDepth();
        GlStateManager.enableTexture2D();
    }

    private static void pose(ModelPlayer p, float headYaw, float headPitch, Emote emote, float t) {
        boolean thin = p == slim;
        for (ModelRenderer r : new ModelRenderer[]{p.bipedHead, p.bipedBody, p.bipedRightArm, p.bipedLeftArm, p.bipedRightLeg, p.bipedLeftLeg}) {
            r.rotateAngleX = r.rotateAngleY = r.rotateAngleZ = 0;
        }
        p.bipedHead.setRotationPoint(0, 0, 0);
        p.bipedBody.setRotationPoint(0, 0, 0);
        p.bipedRightArm.setRotationPoint(-5, thin ? 2.5f : 2, 0);
        p.bipedLeftArm.setRotationPoint(5, thin ? 2.5f : 2, 0);
        p.bipedRightLeg.setRotationPoint(-1.9f, 12, 0);
        p.bipedLeftLeg.setRotationPoint(1.9f, 12, 0);
        // relaxed idle: arms slightly out, breathing
        float breathe = (float) Math.sin(System.currentTimeMillis() / 900.0) * 0.03f;
        p.bipedRightArm.rotateAngleZ = 0.09f + breathe;
        p.bipedLeftArm.rotateAngleZ = -0.09f - breathe;
        p.bipedRightLeg.rotateAngleZ = 0.02f;
        p.bipedLeftLeg.rotateAngleZ = -0.02f;
        p.bipedHead.rotateAngleY = (float) Math.toRadians(headYaw);
        p.bipedHead.rotateAngleX = (float) Math.toRadians(headPitch);
        if (emote != null) emote.apply(p, t, true);
        ModelBase.copyModelAngles(p.bipedRightArm, p.bipedRightArmwear);
        ModelBase.copyModelAngles(p.bipedLeftArm, p.bipedLeftArmwear);
        ModelBase.copyModelAngles(p.bipedRightLeg, p.bipedRightLegwear);
        ModelBase.copyModelAngles(p.bipedLeftLeg, p.bipedLeftLegwear);
        ModelBase.copyModelAngles(p.bipedBody, p.bipedBodyWear);
        ModelBase.copyModelAngles(p.bipedHead, p.bipedHeadwear);
    }
}
