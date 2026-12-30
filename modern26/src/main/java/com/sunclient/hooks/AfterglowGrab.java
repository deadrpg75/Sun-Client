package com.sunclient.hooks;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.sunclient.util.Afterglow;
import net.minecraft.client.Minecraft;

/** Afterglow: copies the finished frame into a GPU buffer and reads it once the GPU is done (no stall). */
public final class AfterglowGrab {
    private AfterglowGrab() {}

    public static void frame() {
        if (!Minecraft.getInstance().isGameLoadFinished()) return;          // the shader comes with the resources
        RenderTarget rt = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTexture tex = rt.getColorTexture();
        if (tex == null || tex.getFormat().blockSize() != 4 || !Afterglow.wantFrame()) return;
        int[] size = Afterglow.size(rt.width, rt.height);
        int w = size[0], h = size[1];
        GpuTexture small = WorldTarget.film(rt, w, h).getColorTexture();
        long ns = System.nanoTime();
        GpuBuffer buf = RenderSystem.getDevice().createBuffer(() -> "Afterglow frame", 9, (long) w * h * 4);
        Afterglow.inFlight.incrementAndGet();
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(small, buf, 0L, 0);
        RenderSystem.queueFencedTask(() -> {
            try (GpuBufferSlice.MappedView v = buf.map(true, false)) {
                Afterglow.frame(v.data(), w, h, ns);
            } finally {
                buf.close();
                Afterglow.inFlight.decrementAndGet();
            }
        });
    }
}
