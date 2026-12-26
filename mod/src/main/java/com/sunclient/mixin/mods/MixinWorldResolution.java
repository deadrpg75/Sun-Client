package com.sunclient.mixin.mods;

import com.sunclient.util.WorldResolution;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solar Flare → World resolution: the world drawn into a smaller buffer, then stretched (see WorldResolution). */
@Mixin(EntityRenderer.class)
public abstract class MixinWorldResolution {
    @Inject(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;renderWorld(FJ)V"), require = 0)
    private void sun$small(float partialTicks, long nanoTime, CallbackInfo ci) { WorldResolution.begin(); }

    @Inject(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;renderWorld(FJ)V", shift = At.Shift.AFTER), require = 0)
    private void sun$stretch(float partialTicks, long nanoTime, CallbackInfo ci) { WorldResolution.end(); }
}
