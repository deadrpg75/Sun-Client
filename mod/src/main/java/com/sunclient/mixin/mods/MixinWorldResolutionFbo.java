package com.sunclient.mixin.mods;

import com.sunclient.util.WorldResolution;
import net.minecraft.client.shader.Framebuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** World resolution: binding the main framebuffer while the world is drawn binds the small buffer. */
@Mixin(Framebuffer.class)
public abstract class MixinWorldResolutionFbo {
    @Inject(method = "bindFramebuffer", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$bind(boolean viewport, CallbackInfo ci) {
        if (WorldResolution.active() && WorldResolution.bindMain((Framebuffer) (Object) this, viewport)) ci.cancel();
    }
}
