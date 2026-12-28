package com.sunclient.hooks;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Something Skybeat draws in the sky (1.21.11 GPU API): a texture plus a static quad mesh (x, y, z, u, v per vertex),
 * drawn like vanilla's End sky (position + texture + colour, translucent, no depth writes) inside the sky pass.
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
        texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, TextureFormat.RGBA8, w, h, 1, 1);
        view = device.createTextureView(texture);
        sampler = RenderSystem.getSamplerCache().getSampler(repeatU ? AddressMode.REPEAT : AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, false);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < vertices; i++) {
            int o = i * 5;
            b.addVertex(xyzuv[o], xyzuv[o + 1], xyzuv[o + 2]).setUv(xyzuv[o + 3], xyzuv[o + 4]).setColor(-1);
        }
        try (MeshData m = b.buildOrThrow()) {
            mesh = device.createBuffer(() -> label + " mesh", GpuBuffer.USAGE_VERTEX, m.vertexBuffer());
        }
        rgba = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
    }

    /** New pixels (ARGB, straight alpha). */
    public void upload(int[] argb) {
        rgba.clear();
        for (int p : argb) rgba.put((byte) (p >> 16)).put((byte) (p >> 8)).put((byte) p).put((byte) (p >>> 24));
        rgba.flip();
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, rgba, NativeImage.Format.RGBA, 0, 0, 0, 0, w, h);
    }

    /** Draw with this view matrix (1.21.11 makes its own pass; {@code pass} is unused). */
    public void draw(Object pass, Matrix4f modelView, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        int count = vertices / 4 * 6;
        GpuBuffer index = indices.getBuffer(count);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(1, 1, 1, alpha), new Vector3f(), new Matrix4f());
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sun Skybeat",
                mc.getMainRenderTarget().getColorTextureView(), OptionalInt.empty(), mc.getMainRenderTarget().getDepthTextureView(), OptionalDouble.empty())) {
            p.setPipeline(RenderPipelines.END_SKY);
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("DynamicTransforms", transforms);
            p.bindTexture("Sampler0", view, sampler);
            p.setVertexBuffer(0, mesh);
            p.setIndexBuffer(index, indices.type());
            p.drawIndexed(0, 0, count, 1);
        }
    }

    /** New pixels that already are red, green, blue, alpha bytes. */
    public void uploadRgba(int[] pixels) { uploadRgba(pixels, 0, h); }

    /** The same for the rows y0 to y1 only. */
    public void uploadRgba(int[] pixels, int y0, int y1) {
        if (y1 <= y0) return;
        rgba.clear();
        rgba.asIntBuffer().put(pixels, y0 * w, (y1 - y0) * w);
        rgba.limit((y1 - y0) * w * 4);
        RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, rgba, NativeImage.Format.RGBA, 0, 0, 0, y0, w, y1 - y0);
    }

    public int width() { return w; }

    public void close() { view.close(); texture.close(); mesh.close(); }

    // standing in the world: in the open, behind something, and behind something as a negative of it
    private static com.mojang.blaze3d.pipeline.RenderPipeline open, covered, negative;

    private static com.mojang.blaze3d.pipeline.RenderPipeline pipeline(String name, com.mojang.blaze3d.platform.DepthTestFunction depth, com.mojang.blaze3d.pipeline.BlendFunction blend) {
        return com.mojang.blaze3d.pipeline.RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
                .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath("sunclient", "pipeline/lyrics_" + name))
                .withVertexShader("core/position_tex_color").withFragmentShader("core/position_tex_color").withSampler("Sampler0")
                .withBlend(blend).withDepthTestFunction(depth).withDepthWrite(false).withCull(false)
                .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS).build();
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
            late[kind] = com.mojang.blaze3d.pipeline.RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
                    .withLocation(net.minecraft.resources.Identifier.fromNamespaceAndPath("sunclient", "pipeline/late_" + kind))
                    .withVertexShader(id).withFragmentShader(id).withShaderDefine(KINDS[kind])
                    .withSampler("Sampler0").withSampler("WorldDepth").withSampler("HandDepth")
                    .withBlend(kind == 3 ? com.mojang.blaze3d.pipeline.BlendFunction.TRANSLUCENT : kind == 2 ? NEGATIVE : com.mojang.blaze3d.pipeline.BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
                    .withDepthTestFunction(com.mojang.blaze3d.platform.DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false).withCull(false)
                    .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS).build();
        }
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        int count = vertices / 4 * 6;
        GpuBuffer index = indices.getBuffer(count);
        Vector4f colour = kind == 3 ? new Vector4f(1, 1, 1, alpha) : new Vector4f(alpha, alpha, alpha, alpha);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, colour, new Vector3f(), new Matrix4f());
        GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sun text", to.getColorTextureView(), OptionalInt.empty())) {
            p.setPipeline(late[kind]);
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("DynamicTransforms", transforms);
            p.bindTexture("Sampler0", view, sampler);
            p.bindTexture("WorldDepth", world.getDepthTextureView(), nearest);
            p.bindTexture("HandDepth", hand.getDepthTextureView(), nearest);
            p.setVertexBuffer(0, mesh);
            p.setIndexBuffer(index, indices.type());
            p.drawIndexed(0, 0, count, 1);
        }
    }

    private static final com.mojang.blaze3d.pipeline.BlendFunction NEGATIVE = new com.mojang.blaze3d.pipeline.BlendFunction(
            com.mojang.blaze3d.platform.SourceFactor.ONE_MINUS_DST_COLOR, com.mojang.blaze3d.platform.DestFactor.ONE_MINUS_SRC_ALPHA,
            com.mojang.blaze3d.platform.SourceFactor.ZERO, com.mojang.blaze3d.platform.DestFactor.ONE);

    /** Draws it against the world's depth (colours multiplied by their opacity). mode: 0 in the open, 1 behind blocks, 2 behind blocks as a negative. */
    public void drawInWorld(com.mojang.blaze3d.pipeline.RenderTarget to, Matrix4f modelView, int mode, float alpha) {
        if (open == null) {
            var normal = com.mojang.blaze3d.pipeline.BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA;
            open = pipeline("open", com.mojang.blaze3d.platform.DepthTestFunction.LEQUAL_DEPTH_TEST, normal);
            covered = pipeline("covered", com.mojang.blaze3d.platform.DepthTestFunction.GREATER_DEPTH_TEST, normal);
            negative = pipeline("negative", com.mojang.blaze3d.platform.DepthTestFunction.GREATER_DEPTH_TEST, NEGATIVE);
        }
        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        int count = vertices / 4 * 6;
        GpuBuffer index = indices.getBuffer(count);
        GpuBufferSlice transforms = RenderSystem.getDynamicUniforms().writeTransform(modelView, new Vector4f(alpha, alpha, alpha, alpha), new Vector3f(), new Matrix4f());
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sun lyrics",
                to.getColorTextureView(), OptionalInt.empty(), to.getDepthTextureView(), OptionalDouble.empty())) {
            p.setPipeline(mode == 0 ? open : mode == 1 ? covered : negative);
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("DynamicTransforms", transforms);
            p.bindTexture("Sampler0", view, sampler);
            p.setVertexBuffer(0, mesh);
            p.setIndexBuffer(index, indices.type());
            p.drawIndexed(0, 0, count, 1);
        }
    }
}
