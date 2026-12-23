package com.sunclient.hooks;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Something Skybeat draws in the sky (26.x GPU API): a texture plus a static quad mesh (x, y, z, u, v per vertex),
 * drawn with vanilla's End sky pipeline (position + texture + colour, translucent) in the sky's own render pass.
 */
public final class SkyGpu {
    private final int w, h, vertices;
    private final GpuTexture texture;
    private final GpuTextureView view;
    private final GpuSampler sampler;
    private final GpuBuffer mesh;
    private final ByteBuffer rgba;

    public SkyGpu(String label, int w, int h, boolean repeatU, float[] xyzuv, int quads) {
        this.w = w; this.h = h; this.vertices = quads * 4;
        var device = RenderSystem.getDevice();
        texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, w, h, 1, 1);
        view = device.createTextureView(texture);
        sampler = RenderSystem.getSamplerCache().getSampler(repeatU ? AddressMode.REPEAT : AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, false);
        try (ByteBufferBuilder bytes = ByteBufferBuilder.exactlySized(vertices * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize())) {
            BufferBuilder b = new BufferBuilder(bytes, PrimitiveTopology.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (int i = 0; i < vertices; i++) {
                int o = i * 5;
                b.addVertex(xyzuv[o], xyzuv[o + 1], xyzuv[o + 2]).setUv(xyzuv[o + 3], xyzuv[o + 4]).setColor(-1);
            }
            try (MeshData m = b.buildOrThrow()) {
                mesh = device.createBuffer(() -> label + " mesh", GpuBuffer.USAGE_VERTEX, m.vertexBuffer());
            }
        }
        rgba = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
    }

    /** New pixels (ARGB, straight alpha). */
    public void upload(int[] argb) {
        rgba.clear();
        for (int p : argb) rgba.put((byte) (p >> 16)).put((byte) (p >> 8)).put((byte) p).put((byte) (p >>> 24));
        rgba.flip();
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, rgba, 0, 0, 0, 0, w, h);
    }

    /** Draw with this view matrix into the sky's render pass. */
    public void draw(Object pass, Matrix4f modelView, float alpha) {
        if (!(pass instanceof RenderPass p)) return;
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        int count = vertices / 4 * 6;
        GpuBuffer index = indices.getBuffer(count);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(1, 1, 1, alpha));
        p.pushDebugGroup(() -> "Sun Skybeat");
        p.setPipeline(RenderSystem.getCompiledPipeline(RenderPipelines.sky(new RenderPipelines.SkyParameters(SkyRenderer.SkyElement.END_SKY)), p.activeSubpass()));
        RenderSystem.bindDefaultUniforms(p);
        p.setUniform("DynamicTransforms", transforms);
        p.setUniform("Sampler0", view, sampler);
        p.setVertexBuffer(0, mesh.slice());
        p.setIndexBuffer(index, indices.type());
        p.drawIndexed(count, 1, 0, 0, 0);
        p.popDebugGroup();
    }
}
