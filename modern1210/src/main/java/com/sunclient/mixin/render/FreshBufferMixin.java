package com.sunclient.mixin.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.opengl.GlCommandEncoder;
import com.sunclient.hooks.FreshBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.nio.ByteBuffer;

/** Writes a FreshBuffer piece without waiting for the GPU. */
@Mixin(GlCommandEncoder.class)
public abstract class FreshBufferMixin {
    @Inject(method = "writeToBuffer", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$fresh(GpuBufferSlice slice, ByteBuffer data, CallbackInfo ci) {
        if (FreshBuffer.write(slice, data)) ci.cancel();
    }
}
