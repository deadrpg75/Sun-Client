package com.sunclient.hooks;

import com.mojang.blaze3d.platform.NativeImage;
import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Glint Colorizer: replaces the glint textures with a tinted copy (or puts the originals back). */
public final class GlintTint {
    private GlintTint() {}

    private static final ResourceLocation[] IDS = {
            ResourceLocation.withDefaultNamespace("textures/misc/enchanted_glint_item.png"),
            ResourceLocation.withDefaultNamespace("textures/misc/enchanted_glint_armor.png")};

    public static void apply() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getResourceManager() == null) return;
        mc.execute(() -> {
            boolean on = Modules.GLINT.on();
            int c = Modules.GLINT.color.get();
            float tr = (c >> 16 & 255) / 255f, tg = (c >> 8 & 255) / 255f, tb = (c & 255) / 255f;
            for (ResourceLocation id : IDS) {
                try (java.io.InputStream in = mc.getResourceManager().getResourceOrThrow(id).open()) {
                    NativeImage img = NativeImage.read(in);
                    if (on) {
                        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) {
                            int p = img.getPixel(x, y);
                            int a = p >>> 24, r = p >> 16 & 255, g = p >> 8 & 255, b = p & 255;
                            int v = Math.max(r, Math.max(g, b));
                            img.setPixel(x, y, a << 24 | Math.round(v * tr) << 16 | Math.round(v * tg) << 8 | Math.round(v * tb));
                        }
                    }
                    mc.getTextureManager().register(id, new net.minecraft.client.renderer.texture.DynamicTexture(() -> "Sun Client glint", img));
                } catch (Exception e) {
                    com.sunclient.SunClient.LOG.warn("Glint tint failed for {}: {}", id, e.toString());
                }
            }
        });
    }
}
