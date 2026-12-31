package com.sunclient.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.device.GpuSurface;
import com.sunclient.hooks.FreeFrames;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Without a picture of the screen's, Minecraft draws the frame and leaves out handing it over (FreeFrames). */
@Mixin(Minecraft.class)
public abstract class FreeFramesMixin {
    @WrapOperation(method = "renderFrame", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/device/GpuSurface;acquireNextTexture()V"), require = 0)
    private void sun$whenReady(GpuSurface surface, Operation<Void> acquire) {
        if (FreeFrames.due()) acquire.call(surface);
    }
}
