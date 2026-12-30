package com.sunclient.mixin.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.sunclient.hooks.FreshBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The minimap mod's vertex buffer, if that mod is installed: see FreshBuffer. */
@Pseudo
@Mixin(targets = "xaero.lib.client.graphics.DynamicImmediateGpuBuffer", remap = false)
public abstract class MinimapBufferMixin {
    @Inject(method = "allocateSlice(J)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;", at = @At("RETURN"), require = 0, remap = false)
    private void sun$piece(long length, CallbackInfoReturnable<GpuBufferSlice> cir) { FreshBuffer.piece(cir.getReturnValue()); }
}
