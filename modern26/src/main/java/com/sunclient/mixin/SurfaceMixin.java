package com.sunclient.mixin;

import com.sunclient.hooks.RetinaSwitch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * At 1x in a Retina window the swapchain is smaller than the window on purpose, and Vulkan on macOS then reports every
 * image as "suboptimal". Minecraft answered by rebuilding the swapchain every frame, waiting for the GPU to go idle each
 * time. While we hold the size to 1x that report is ignored; a swapchain that is really out of date is still rebuilt.
 */
@Mixin(targets = "com.mojang.renderpearl.backend.vulkan.VulkanGpuSurface")
public abstract class SurfaceMixin {
    @Shadow private boolean swapchainOutOfDate;

    @Inject(method = "isSuboptimal", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$oneXIsFine(CallbackInfoReturnable<Boolean> cir) {
        if (RetinaSwitch.hiDpiWindow && RetinaSwitch.oneX()) cir.setReturnValue(swapchainOutOfDate);
    }
}
