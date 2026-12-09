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
        com.vortexclient.cosmetic.Wardrobe.Motion mo = new com.vortexclient.cosmetic.Wardrobe.Motion();
        com.vortexclient.cosmetic.Wardrobe.render(m, com.vortexclient.cosmetic.Catalog.mine(), mo, m == slim);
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

    private static com.vortexclient.gui.lobby.Wings wings;

    /**
     * A small "look" preview for the locker: your skin (or another account's) in a lobby pose, wearing a cape or
     * the wings, optionally doing an emote. Seated poses sit on an invisible ledge; yaw 180 shows the back (capes).
     */
    public static void drawLook(float cx, float feetY, float height, float yaw, com.vortexclient.gui.lobby.Looks.Pose pose,
                                String cape, Emote emote, float t, String skin) {
        drawLook(cx, feetY, height, yaw, pose, cape, emote, t, skin, null);
    }

    /** The same, also wearing {@code fit} (wings, halo, headphones... null = nothing besides the cape). */
    public static void drawLook(float cx, float feetY, float height, float yaw, com.vortexclient.gui.lobby.Looks.Pose pose,
                                String cape, Emote emote, float t, String skin, com.vortexclient.cosmetic.Fit fit) {
        Minecraft mc = Minecraft.getMinecraft();
        if (wide == null) { wide = new ModelPlayer(0f, false); slim = new ModelPlayer(0f, true); }
        com.vortexclient.util.Skins.Entry other = skin == null ? null : com.vortexclient.util.Skins.get(skin);
        boolean thin = other == null ? SkinManager.slim() : other.slim;
        ModelPlayer m = thin ? slim : wide;
        com.vortexclient.gui.lobby.Stage.Actor a = new com.vortexclient.gui.lobby.Stage.Actor();
        a.pose = pose == com.vortexclient.gui.lobby.Looks.Pose.BED ? com.vortexclient.gui.lobby.Looks.Pose.STAND : pose;
        a.emote = emote;
        a.emoteT = t;
        com.vortexclient.gui.lobby.Stage.pose(m, a, (System.currentTimeMillis() % 3600000L) / 1000f);
        net.minecraft.util.ResourceLocation tex = other == null ? SkinManager.skin() : other.texture;
        float scale = height / 2.0f;
        boolean seated = pose == com.vortexclient.gui.lobby.Looks.Pose.SIT || pose == com.vortexclient.gui.lobby.Looks.Pose.LOG;
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.depthFunc(515);
        GlStateManager.clear(256);
        GlStateManager.enableColorMaterial();
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, feetY + (seated ? scale * 0.6f : 0), 150);
        GlStateManager.scale(-scale, scale, scale);
        GlStateManager.rotate(180, 0, 0, 1);
        GlStateManager.rotate(135, 0, 1, 0);
        RenderHelper.enableStandardItemLighting();
        GlStateManager.rotate(-135, 0, 1, 0);
        GlStateManager.rotate(-8, 1, 0, 0);
        GlStateManager.rotate(180 + yaw, 0, 1, 0);
        GlStateManager.scale(-1, -1, 1);
        GlStateManager.translate(0, -1.501f, 0);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.color(1f, 1f, 1f, 1f);
        GlStateManager.enableAlpha();
        GlStateManager.disableCull();
        mc.getTextureManager().bindTexture(tex);
        float s = 0.0625f;
        for (ModelRenderer part : new ModelRenderer[]{m.bipedHead, m.bipedBody, m.bipedRightArm, m.bipedLeftArm,
                m.bipedRightLeg, m.bipedLeftLeg, m.bipedHeadwear, m.bipedBodyWear, m.bipedRightArmwear,
                m.bipedLeftArmwear, m.bipedRightLegwear, m.bipedLeftLegwear}) part.render(s);
        if ("wings".equals(cape)) {
            if (wings == null) wings = new com.vortexclient.gui.lobby.Wings();
            wings.render(s, 0.35f + 0.25f * (float) Math.sin(((System.currentTimeMillis() % 3600000L) / 1000f) * 2), 0);
        } else {
            net.minecraft.util.ResourceLocation c = cape == null ? null : com.vortexclient.gui.lobby.Capes.texture(cape);
            if (c != null) {
                mc.getTextureManager().bindTexture(c);
                GlStateManager.pushMatrix();
                GlStateManager.translate(0, 0, 0.125f);
                GlStateManager.rotate(seated ? 40 : 8, 1, 0, 0);
                GlStateManager.rotate(180, 0, 1, 0);
                m.renderCape(s);
                GlStateManager.popMatrix();
            }
        }
        if (fit != null && !fit.isEmpty()) {
            com.vortexclient.cosmetic.Wardrobe.Motion mo = new com.vortexclient.cosmetic.Wardrobe.Motion();
            com.vortexclient.cosmetic.Wardrobe.render(m, fit, mo, thin);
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

    /**
     * A pet on its own for cards and the pet emote bar: feet at (cx, feetY), {@code height} GUI units per block, turned
     * by {@code yaw}, doing pet emote {@code emote} (style 0..4, -1 = idle) at {@code emoteT} seconds.
     */
    public static void drawPet(float cx, float feetY, float height, float yaw, com.vortexclient.cosmetic.Cosmetic pet, int emote, float emoteT) {
        if (pet == null) return;
        float scale = height;
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.depthFunc(515);
        GlStateManager.clear(256);
        GlStateManager.enableColorMaterial();
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, feetY, 150);
        GlStateManager.scale(-scale, scale, scale);
        GlStateManager.rotate(180, 0, 0, 1);
        GlStateManager.rotate(135, 0, 1, 0);
        RenderHelper.enableStandardItemLighting();
        GlStateManager.rotate(-135, 0, 1, 0);
        GlStateManager.rotate(-10, 1, 0, 0);
        GlStateManager.enableRescaleNormal();
        GlStateManager.enableAlpha();
        GlStateManager.color(1f, 1f, 1f, 1f);
        com.vortexclient.cosmetic.PetModel.Anim a = new com.vortexclient.cosmetic.PetModel.Anim();
        a.time = (System.currentTimeMillis() % 3600000L) / 1000f;
        a.emote = emote;
        a.emoteT = emoteT;
        a.headPitch = -8;
        a.fly = pet.style == com.vortexclient.cosmetic.Catalog.PET_DRAGON ? 0.4f : 0;
        com.vortexclient.cosmetic.Pets.draw(pet, a, 0, 0, 0, -yaw);
        GlStateManager.popMatrix();
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableRescaleNormal();
        OpenGlHelper.setActiveTexture(OpenGlHelper.lightmapTexUnit);
        GlStateManager.disableTexture2D();
        OpenGlHelper.setActiveTexture(OpenGlHelper.defaultTexUnit);
        GlStateManager.disableDepth();
        GlStateManager.enableTexture2D();
    }
}
