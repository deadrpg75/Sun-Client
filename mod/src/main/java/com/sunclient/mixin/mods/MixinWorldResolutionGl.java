package com.sunclient.mixin.mods;

import com.sunclient.util.WorldResolution;
import net.minecraft.client.renderer.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** World resolution: a window-sized viewport while the world is drawn becomes the small buffer's size. */
@Mixin(GlStateManager.class)
public abstract class MixinWorldResolutionGl {
    @Inject(method = "viewport", at = @At("HEAD"), cancellable = true, require = 0)
    private static void sun$viewport(int x, int y, int w, int h, CallbackInfo ci) {
        if (WorldResolution.active() && WorldResolution.viewport(x, y, w, h)) ci.cancel();
    }
}
