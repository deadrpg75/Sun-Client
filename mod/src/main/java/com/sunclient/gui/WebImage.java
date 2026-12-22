package com.sunclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/** Downloaded pictures (project icons) as textures, uploaded the first time they are drawn. */
final class WebImage {
    private WebImage() {}

    private static final Map<String, ResourceLocation> TEX = new HashMap<String, ResourceLocation>();

    /** px = {width, height, ARGB...} */
    static void draw(String url, int[] px, float x, float y, float size) {
        ResourceLocation id = TEX.get(url);
        if (id == null) {
            DynamicTexture t = new DynamicTexture(px[0], px[1]);
            System.arraycopy(px, 2, t.getTextureData(), 0, px[0] * px[1]);
            t.updateDynamicTexture();
            id = Minecraft.getMinecraft().getTextureManager().getDynamicTextureLocation("sun_web", t);
            TEX.put(url, id);
        }
        Minecraft.getMinecraft().getTextureManager().bindTexture(id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager.enableTexture2D();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 771);
        GlStateManager.color(1, 1, 1, 1);
        Tessellator tess = Tessellator.getInstance();
        WorldRenderer wr = tess.getWorldRenderer();
        wr.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
        wr.pos(x, y + size, 0).tex(0, 1).endVertex();
        wr.pos(x + size, y + size, 0).tex(1, 1).endVertex();
        wr.pos(x + size, y, 0).tex(1, 0).endVertex();
        wr.pos(x, y, 0).tex(0, 0).endVertex();
        tess.draw();
    }
}
