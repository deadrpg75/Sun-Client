package com.sunclient.hooks;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.resources.Identifier;

/** The smaller picture the world is drawn into (WorldScale) and the pass that scales it up. 26.4's rendering API. */
public final class WorldTarget {
    private static RenderTarget small;
    private static RenderPipeline pipeline;

    private WorldTarget() {}

    public static RenderTarget get(int w, int h) {
        if (small == null) {
            small = new TextureTarget("Sun Client world", w, h, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
            // Iris counts how often a target was rebuilt and compares only that number, so two targets with the same count
            // look like the same depth buffer. Start this one far away from the window's.
            for (int i = 0; i < 100_000; i++) small.destroyBuffers();
            small.createBuffers(w, h);
        }
        return small;
    }

    /** Draws the small picture over the whole of "to", sharpened. */
    public static void upscale(RenderTarget to) {
        if (pipeline == null) pipeline = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("sunclient", "pipeline/world_upscale"))
                .withVertexShader("core/screentriangle")
                .withFragmentShader(Identifier.fromNamespaceAndPath("sunclient", "core/world_upscale"))
                .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
                .withPrimitiveTopology(com.mojang.renderpearl.api.pipeline.PrimitiveTopology.TRIANGLES)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .build();
        try (var pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Sun Client world upscale",
                net.minecraft.client.renderer.RenderPassLayouts.COLOR_ONLY, to.getColorTextureView())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline, pass.activeSubpass()));
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("InSampler", small.getColorTextureView(), RenderSystem.getSamplerCache().getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        }
    }
}
