package com.vortexclient.gui.lobby;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ModelBase;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.ResourceLocation;

import java.awt.*;
import java.awt.image.BufferedImage;

/**
 * Elytra wings, the Flappy Blocks reward (1.8.9 has no elytra, so the model is built here the way later versions
 * shape it: two 10 x 20 x 2 wings hanging from the shoulders). A Sun Client texture: dusk membrane with gold ribs.
 */
public final class Wings extends ModelBase {
    private static ResourceLocation tex;
    private final ModelRenderer left, right;

    public Wings() {
        textureWidth = 64;
        textureHeight = 32;
        left = new ModelRenderer(this, 22, 0);
        left.addBox(-10, 0, 0, 10, 20, 2, 1f);
        right = new ModelRenderer(this, 22, 0);
        right.mirror = true;
        right.addBox(0, 0, 0, 10, 20, 2, 1f);
    }

    public static ResourceLocation texture() {
        if (tex != null) return tex;
        BufferedImage img = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        // the wing faces live at u 22..46, v 0..22 (box 10 x 20 x 2)
        g.setPaint(new GradientPaint(0, 2, new Color(0x3B2A78), 0, 22, new Color(0xE0708A)));
        g.fillRect(22, 0, 26, 24);
        g.setColor(new Color(0xFFD27A));
        for (int x = 24; x < 46; x += 4) g.fillRect(x, 2, 1, 20);       // ribs
        g.fillRect(22, 2, 26, 1);
        g.setColor(new Color(255, 240, 200, 120));
        for (int i = 0; i < 12; i++) g.fillRect(25 + (i * 7) % 20, 5 + (i * 5) % 15, 1, 1);
        g.dispose();
        tex = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("sun_wings", new DynamicTexture(img));
        return tex;
    }

    /**
     * Renders in the player model's space (after the usual scale(-1,-1,1) / translate). {@code spread} 0 = folded
     * on the back, 1 = wide open for gliding, {@code flap} adds a beat.
     */
    public void render(float scale, float spread, float flap) {
        float x = 0.2617994f + spread * 0.25f, z = -0.2617994f - spread * 1.05f - flap * 0.35f, y = 0;
        left.rotateAngleX = x; left.rotateAngleZ = z; left.rotateAngleY = y;
        left.rotationPointX = 5; left.rotationPointY = 0;
        right.rotateAngleX = x; right.rotateAngleZ = -z; right.rotateAngleY = -y;
        right.rotationPointX = -5; right.rotationPointY = 0;
        Minecraft.getMinecraft().getTextureManager().bindTexture(texture());
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 0.125f);
        GlStateManager.enableBlend();
        left.render(scale);
        right.render(scale);
        GlStateManager.popMatrix();
    }
}
