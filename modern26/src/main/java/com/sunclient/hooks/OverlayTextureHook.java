package com.sunclient.hooks;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.sunclient.module.Modules;

/** Repaints the red rows of Minecraft's entity overlay texture with the Sunburn colour (or back to red). */
public final class OverlayTextureHook {
    private OverlayTextureHook() {}

    /** The overlay's GPU texture, kept open by OverlayTextureMixin (vanilla closes its handle after the first upload). */
    public static GpuTexture texture;
    private static final int VANILLA = 0xB2FF0000;

    public static void repaint() {
        GpuTexture t = texture;
        if (t == null) return;
        int c = Modules.HIT_COLOR.on() ? Modules.HIT_COLOR.color.argb() : VANILLA;
        try (NativeImage img = new NativeImage(16, 16, false)) {
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++)
                img.setPixel(x, y, y < 8 ? c : ((int) ((1.0F - x / 15.0F * 0.75F) * 255.0F) << 24) | 0xFFFFFF);
            img.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), t);
        } catch (Exception ignored) {
            // the driver refused the write: the hit colour stays as it was
        }
    }
}
