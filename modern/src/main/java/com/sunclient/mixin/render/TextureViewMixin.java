package com.sunclient.mixin.render;

import com.mojang.blaze3d.opengl.DirectStateAccess;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.opengl.GlTextureView;
import com.mojang.blaze3d.textures.GpuTexture;
import com.sunclient.hooks.FramePasses;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A texture and the view of its full size share one framebuffer, so terrain and everything else draw in one pass. */
@Mixin(GlTextureView.class)
public abstract class TextureViewMixin {
    @Inject(method = "getFbo", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$shared(DirectStateAccess dsa, GpuTexture depth, CallbackInfoReturnable<Integer> cir) {
        GlTextureView v = (GlTextureView) (Object) this;
        if (FramePasses.on && v.baseMipLevel() == 0) cir.setReturnValue(((GlTexture) v.texture()).getFbo(dsa, depth));
    }
}
