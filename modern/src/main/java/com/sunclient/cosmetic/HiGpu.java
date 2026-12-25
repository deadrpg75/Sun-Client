package com.sunclient.cosmetic;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.AbstractTexture;

import java.nio.ByteBuffer;

/** The version-specific part of {@link HiTex}: a mipmapped RGBA texture and writes into it. */
final class HiGpu extends AbstractTexture {
    private final int texW, texH;

    HiGpu(String label, int w, int h, int levels) {
        this.texW = Math.max(1, w);
        this.texH = Math.max(1, h);
        // a wide texture has no level for its last halvings (height 0): asking for one makes the whole texture draw black
        levels = Math.max(1, Math.min(levels, 32 - Integer.numberOfLeadingZeros(Math.min(texW, texH))));
        var device = RenderSystem.getDevice();
        texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, levels);
        textureView = device.createTextureView(texture);
        sampler = RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, levels > 1);
    }

    /** RGBA bytes for rows {@code y .. y + rows} of mip level {@code level} (width {@code w}). */
    void write(ByteBuffer rgba, int level, int y, int w, int rows) {
        // The GPU's own mip size can be smaller than ours on very thin art (height 0 at a deep level), and the
        // driver throws "Dest texture is not large enough" on the render thread. Clip the write to what exists.
        int levelW = texW >> level, levelH = texH >> level;
        if (levelW <= 0 || levelH <= 0) return;
        int cw = Math.min(w, levelW);
        int cr = Math.min(rows, levelH - y);
        if (cw <= 0 || cr <= 0 || y < 0 || y >= levelH) return;
        if (cw != w || cr != rows) return;   // our data doesn't fit this level: skip rather than write a wrong slice
        try {
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, rgba, NativeImage.Format.RGBA, level, 0, 0, y, w, rows);
        } catch (IllegalArgumentException badSize) {
            // The driver rejected this slice (the cosmetic stays unpainted). A bad texture must never stop the game.
        }
    }
}
