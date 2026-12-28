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
    private static RenderTarget small, before;         // before = the world's depth as it was before the hand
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

    // ------------------------------------------------------------------ text in the world, at the window's full size

    /** Lyrics and the Skybeat player are drawn after the world was scaled up, against the small picture's depth. */
    private record Late(SkyGpu what, org.joml.Matrix4f view, int kind, float alpha) {}

    private static final java.util.List<Late> LATE = new java.util.ArrayList<>();
    private static boolean on, kept;
    private static com.mojang.blaze3d.buffers.GpuBufferSlice projection;

    /** The world is about to be drawn into the small picture. */
    public static void begin() { on = true; kept = false; LATE.clear(); }

    /** Draws it later, at the window's size. False = the world isn't scaled, draw it now. kind: see SkyGpu.drawLate. */
    public static boolean later(SkyGpu what, org.joml.Matrix4f view, int kind, float alpha) {
        if (!on) return false;
        LATE.add(new Late(what, new org.joml.Matrix4f(view), kind, alpha));
        return true;
    }

    /** The world is drawn, the hand isn't yet: keeps the depth and the projection for what comes later. */
    public static void keep() {
        if (!on || LATE.isEmpty()) return;
        if (before == null) before = new TextureTarget("Sun Client world depth", small.width, small.height, true);
        else if (before.width != small.width || before.height != small.height) before.resize(small.width, small.height);
        before.copyDepthFrom(small);
        projection = RenderSystem.getProjectionMatrixBuffer();
        kept = true;
    }

    /** After the upscale. */
    public static void late(RenderTarget to) {
        on = false;
        if (!kept || LATE.isEmpty()) return;
        RenderSystem.backupProjectionMatrix();
        try {
            RenderSystem.setProjectionMatrix(projection, com.mojang.blaze3d.ProjectionType.PERSPECTIVE);
            for (Late l : LATE) l.what.drawLate(to, before, small, l.view, l.kind, l.alpha);
        } finally {
            RenderSystem.restoreProjectionMatrix();
            LATE.clear();
        }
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
