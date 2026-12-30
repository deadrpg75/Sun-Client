package com.sunclient.hooks;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import net.minecraft.client.Minecraft;

/**
 * Fewer full-screen passes per frame. A GPU like Apple's loads and stores the whole picture every time the framebuffer
 * changes: at Retina size that's 5 million pixels of colour and depth, about ten times a frame, for passes that draw
 * little or nothing. Here the world, the hand and the HUD stay on one framebuffer, and passes nobody sees are left out.
 */
public final class FramePasses {
    private FramePasses() {}

    /** Off for comparisons (ShaderBench "passes=off"). */
    public static boolean on = !RetinaSwitch.VULKAN;
    /** Something glows in this frame, so the outline picture is needed. */
    public static boolean glowing = true;

    /** The depth of the target the game draws into right now. */
    public static boolean mainDepth(GpuTexture depth) {
        if (!on || !(depth instanceof GlTexture)) return false;
        RenderTarget t = Minecraft.getInstance().getMainRenderTarget();
        return t != null && t.getDepthTexture() == depth && t.getColorTexture() instanceof GlTexture;
    }

    public static GlTexture mainColor() { return (GlTexture) Minecraft.getInstance().getMainRenderTarget().getColorTexture(); }

    /** The clear of the outline picture, once a frame: not needed when nothing glows. */
    public static boolean skipClear(GpuTexture color) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.levelRenderer == null || mc.level == null) return false;
        RenderTarget outline = mc.levelRenderer.entityOutlineTarget();
        return outline != null && outline.getColorTexture() == color && !glowing && on;
    }
}
