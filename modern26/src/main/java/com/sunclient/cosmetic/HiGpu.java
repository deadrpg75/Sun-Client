package com.sunclient.cosmetic;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

import java.nio.ByteBuffer;

/** The version-specific part of {@link HiTex} (26.x GPU API): a mipmapped RGBA texture and writes into it. */
final class HiGpu {
    private final com.mojang.renderpearl.api.textures.GpuTexture texture;
    private final com.mojang.renderpearl.api.textures.GpuTextureView textureView;
    private final com.mojang.renderpearl.api.textures.GpuSampler sampler;
    private final int texW, texH;

    HiGpu(String label, int w, int h, int levels) {
        this.texW = Math.max(1, w);
        this.texH = Math.max(1, h);
        // a wide texture has no level for its last halvings (height 0): asking for one makes the whole texture draw black
        levels = Math.max(1, Math.min(levels, 32 - Integer.numberOfLeadingZeros(Math.min(texW, texH))));
        var device = RenderSystem.getDevice();
        texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, w, h, 1, levels);
        textureView = device.createTextureView(texture);
        sampler = RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, levels > 1);
    }

    net.minecraft.client.renderer.texture.TextureResources handle() { return new net.minecraft.client.renderer.texture.TextureResources(texture, textureView, sampler); }

    /** RGBA bytes for rows {@code y .. y + rows} of mip level {@code level} (width {@code w}). */
    void write(ByteBuffer rgba, int level, int y, int w, int rows) {
        // thin art can have a mip level the GPU makes 0 pixels tall: skip writes that don't fit, never crash the game
        int levelW = texW >> level, levelH = texH >> level;
        if (levelW <= 0 || levelH <= 0 || y < 0 || w > levelW || y + rows > levelH) return;
        try {
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, rgba, level, 0, 0, y, w, rows);
        } catch (IllegalArgumentException badSize) {
            // the driver rejected this slice; the cosmetic stays unpainted
        }
    }
}
