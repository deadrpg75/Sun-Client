package com.sunclient.hooks;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.resources.ResourceLocation;

import java.util.OptionalInt;

/** The smaller picture the world is drawn into (WorldScale) and the pass that scales it up. 1.21.11's rendering API. */
public final class WorldTarget {
    private static RenderTarget small;
    private static RenderPipeline pipeline;

    private WorldTarget() {}

    public static RenderTarget get(int w, int h) {
        if (small == null) {
            small = new TextureTarget("Sun Client world", w, h, true);
            // Iris counts how often a target was rebuilt and compares only that number, so two targets with the same count
            // look like the same depth buffer. Start this one far away from the window's.
            for (int i = 0; i < 100_000; i++) small.destroyBuffers();
            small.createBuffers(w, h);
        } else if (small.width != w || small.height != h) small.resize(w, h);
        return small;
    }

    /** Draws the small picture over the whole of "to", sharpened. */
    public static void upscale(RenderTarget to) {
        if (pipeline == null) pipeline = RenderPipeline.builder()
                .withLocation(ResourceLocation.fromNamespaceAndPath("sunclient", "pipeline/world_upscale"))
                .withVertexShader("core/screenquad")
                .withFragmentShader(ResourceLocation.fromNamespaceAndPath("sunclient", "core/world_upscale"))
                .withSampler("InSampler")
                .withDepthWrite(false)
                .withDepthTestFunction(com.mojang.blaze3d.platform.DepthTestFunction.NO_DEPTH_TEST)
                .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
                .build();
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sun Client world upscale", to.getColorTextureView(), OptionalInt.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            small.getColorTexture().setTextureFilter(FilterMode.LINEAR, false);
            pass.bindSampler("InSampler", small.getColorTextureView());
            pass.draw(0, 3);
        }
    }
}
