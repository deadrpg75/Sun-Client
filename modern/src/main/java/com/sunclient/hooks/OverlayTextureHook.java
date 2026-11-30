package com.sunclient.hooks;

import com.mojang.blaze3d.platform.NativeImage;
import com.sunclient.module.Modules;
import net.minecraft.client.renderer.texture.DynamicTexture;

/** Repaints the red rows of Minecraft's entity overlay texture with the Sunburn colour (or back to red). */
public final class OverlayTextureHook {
    private OverlayTextureHook() {}

    public static DynamicTexture texture;
    private static final int VANILLA = 0xB2FF0000;

    public static void repaint() {
        DynamicTexture t = texture;
        if (t == null) return;
        NativeImage img = t.getPixels();
        if (img == null) return;
        int c = Modules.HIT_COLOR.on() ? Modules.HIT_COLOR.color.argb() : VANILLA;
        for (int y = 0; y < 8; y++) for (int x = 0; x < 16; x++) img.setPixel(x, y, c);
        t.upload();
    }
}
