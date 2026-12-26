package com.sunclient.ui;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/** Downloaded pictures (project icons) as textures, uploaded the first time they are drawn. */
final class WebImage {
    private WebImage() {}

    private static final Map<String, ResourceLocation> TEX = new HashMap<>();

    /** px = {width, height, ARGB...} */
    static void draw(String url, int[] px, float x, float y, float size) {
        if (RenderUtil.G == null) return;
        ResourceLocation id = TEX.get(url);
        if (id == null) {
            id = ResourceLocation.fromNamespaceAndPath("sunclient", "web/" + TEX.size());
            NativeImage img = new NativeImage(px[0], px[1], false);
            for (int i = 0; i < px[0] * px[1]; i++) img.setPixel(i % px[0], i / px[0], px[2 + i]);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Sun Client web image", img));
            TEX.put(url, id);
        }
        RenderUtil.push();
        RenderUtil.translate(x, y);
        RenderUtil.scale(size / px[0], size / px[1]);
        RenderUtil.G.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0, 0, px[0], px[1], px[0], px[1], 0xFFFFFFFF);
        RenderUtil.pop();
    }
}
