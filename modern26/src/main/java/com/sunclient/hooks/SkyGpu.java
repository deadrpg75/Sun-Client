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

    /** New pixels that already are red, green, blue, alpha bytes. */
    public void uploadRgba(int[] pixels) { uploadRgba(pixels, 0, h); }

    /** The same for the rows y0 to y1 only. */
    public void uploadRgba(int[] pixels, int y0, int y1) {
        if (y1 <= y0) return;
        rgba.clear();
        rgba.asIntBuffer().put(pixels, y0 * w, (y1 - y0) * w);
        rgba.limit((y1 - y0) * w * 4);
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, rgba, 0, 0, 0, y0, w, y1 - y0);
    }

    public int width() { return w; }

    public void close() { view.close(); texture.close(); mesh.close(); }

    // standing in the world: in the open, behind something, and behind something as a negative of it
    private static com.mojang.blaze3d.pipeline.RenderPipeline open, covered, negative;

    private static com.mojang.blaze3d.pipeline.RenderPipeline pipeline(String name, com.mojang.renderpearl.api.pipeline.CompareOp depth, com.mojang.renderpearl.api.pipeline.BlendFunction blend) {
        return com.mojang.blaze3d.pipeline.RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.SAMPLER0)
                .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath("sunclient", "pipeline/lyrics_" + name))
                .withVertexShader("core/position_tex_color").withFragmentShader("core/position_tex_color")
                .withColorTargetState(new com.mojang.renderpearl.api.pipeline.ColorTargetState(blend))
                .withDepthStencilState(new com.mojang.renderpearl.api.pipeline.DepthStencilState(depth, false)).withCull(false)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS).build();
    }

    // the same things after the world was scaled up to the window (WorldTarget.late): the shader looks up the world's depth
    private static final com.mojang.blaze3d.pipeline.RenderPipeline[] late = new com.mojang.blaze3d.pipeline.RenderPipeline[4];
    private static final String[] KINDS = {"OPEN", "COVERED", "NEGATIVE", "SKY"};

    /**
     * Draws it at the full size of "to". world = the depth before the hand, hand = after it.
     * kind: 0 in the open, 1 behind blocks, 2 behind blocks as a negative, 3 in the sky (straight alpha).
     */
    public void drawLate(com.mojang.blaze3d.pipeline.RenderTarget to, com.mojang.blaze3d.pipeline.RenderTarget world, com.mojang.blaze3d.pipeline.RenderTarget hand,
                         Matrix4f modelView, int kind, float alpha) {
        if (late[kind] == null) {
            var id = net.minecraft.resources.Identifier.fromNamespaceAndPath("sunclient", "core/late");
            late[kind] = com.mojang.blaze3d.pipeline.RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                    .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(net.minecraft.client.renderer.BindGroupLayouts.SAMPLER0)
                    .withBindGroupLayout(com.mojang.renderpearl.api.pipeline.BindGroupLayout.builder()
                            .withUniform("WorldDepth", com.mojang.renderpearl.api.pipeline.UniformType.COMBINED_IMAGE_SAMPLER)
                            .withUniform("HandDepth", com.mojang.renderpearl.api.pipeline.UniformType.COMBINED_IMAGE_SAMPLER).build())
                    .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath("sunclient", "pipeline/late_" + kind))
                    .withVertexShader(id).withFragmentShader(id).withShaderDefine(KINDS[kind])
                    .withColorTargetState(new com.mojang.renderpearl.api.pipeline.ColorTargetState(kind == 3 ? com.mojang.renderpearl.api.pipeline.BlendFunction.TRANSLUCENT
                            : kind == 2 ? NEGATIVE : com.mojang.renderpearl.api.pipeline.BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).withCull(false)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS).build();
        }
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        int count = vertices / 4 * 6;
        GpuBuffer index = indices.getBuffer(count);
        Vector4f colour = kind == 3 ? new Vector4f(1, 1, 1, alpha) : new Vector4f(alpha, alpha, alpha, alpha);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, colour);
        GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sun text",
                net.minecraft.client.renderer.RenderPassLayouts.COLOR_ONLY, to.getColorTextureView())) {
            p.setPipeline(RenderSystem.getCompiledPipeline(late[kind], p.activeSubpass()));
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("DynamicTransforms", transforms);
            p.setUniform("Sampler0", view, sampler);
            p.setUniform("WorldDepth", world.getDepthTextureView(), nearest);
            p.setUniform("HandDepth", hand.getDepthTextureView(), nearest);
            p.setVertexBuffer(0, mesh.slice());
            p.setIndexBuffer(index, indices.type());
            p.drawIndexed(count, 1, 0, 0, 0);
        }
    }

    private static final com.mojang.renderpearl.api.pipeline.BlendFunction NEGATIVE = new com.mojang.renderpearl.api.pipeline.BlendFunction(
            com.mojang.renderpearl.api.pipeline.BlendFactor.ONE_MINUS_DST_COLOR, com.mojang.renderpearl.api.pipeline.BlendFactor.ONE_MINUS_SRC_ALPHA,
            com.mojang.renderpearl.api.pipeline.BlendFactor.ZERO, com.mojang.renderpearl.api.pipeline.BlendFactor.ONE);

    /**
     * Draws it against the world's depth (colours multiplied by their opacity; near is 1 and far is 0 here).
     * mode: 0 in the open, 1 behind blocks, 2 behind blocks as a negative.
     */
    public void drawInWorld(com.mojang.blaze3d.pipeline.RenderTarget to, Matrix4f modelView, int mode, float alpha) {
        if (open == null) {
            var normal = com.mojang.renderpearl.api.pipeline.BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA;
            open = pipeline("open", com.mojang.renderpearl.api.pipeline.CompareOp.GREATER_THAN_OR_EQUAL, normal);
            covered = pipeline("covered", com.mojang.renderpearl.api.pipeline.CompareOp.LESS_THAN, normal);
            negative = pipeline("negative", com.mojang.renderpearl.api.pipeline.CompareOp.LESS_THAN, NEGATIVE);
        }
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
        int count = vertices / 4 * 6;
        GpuBuffer index = indices.getBuffer(count);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(alpha, alpha, alpha, alpha));
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sun lyrics",
                net.minecraft.client.renderer.RenderPassLayouts.COLOR_DEPTH, to.getColorTextureView(), to.getDepthTextureView())) {
            p.setPipeline(RenderSystem.getCompiledPipeline(mode == 0 ? open : mode == 1 ? covered : negative, p.activeSubpass()));
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("DynamicTransforms", transforms);
            p.setUniform("Sampler0", view, sampler);
            p.setVertexBuffer(0, mesh.slice());
            p.setIndexBuffer(index, indices.type());
            p.drawIndexed(count, 1, 0, 0, 0);
        }
    }
}
