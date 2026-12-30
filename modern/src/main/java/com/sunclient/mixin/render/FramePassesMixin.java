package com.sunclient.mixin.render;

import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.mojang.blaze3d.opengl.GlDevice;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.textures.GpuTexture;
import com.sunclient.hooks.FramePasses;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** See FramePasses. */
@Mixin(GlCommandEncoder.class)
public abstract class FramePassesMixin {
    @Shadow @Final private GlDevice device;
    @Shadow private boolean inRenderPass;

    /** The main depth is cleared on the framebuffer everything is drawn with, instead of one of its own. */
    @Inject(method = "clearDepthTexture", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$depth(GpuTexture depth, double value, CallbackInfo ci) {
        if (inRenderPass || !FramePasses.mainDepth(depth)) return;
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, FramePasses.mainColor().getFbo(device.directStateAccess(), depth));
        GL11.glClearDepth(value);
        GlStateManager._depthMask(true);
        GlStateManager._disableScissorTest();
        GlStateManager._clear(GL11.GL_DEPTH_BUFFER_BIT);
        ci.cancel();
    }

    @Inject(method = "clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;ILcom/mojang/blaze3d/textures/GpuTexture;D)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$outline(GpuTexture color, int c, GpuTexture depth, double value, CallbackInfo ci) {
        if (!inRenderPass && FramePasses.skipClear(color)) ci.cancel();
    }
}
