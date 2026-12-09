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
    HiGpu(String label, int w, int h, int levels) {
        var device = RenderSystem.getDevice();
        texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, levels);
        textureView = device.createTextureView(texture);
        sampler = RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, levels > 1);
    }

    /** RGBA bytes for rows {@code y .. y + rows} of mip level {@code level} (width {@code w}). */
    void write(ByteBuffer rgba, int level, int y, int w, int rows) {
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, rgba, NativeImage.Format.RGBA, level, 0, 0, y, w, rows);
    }
}
