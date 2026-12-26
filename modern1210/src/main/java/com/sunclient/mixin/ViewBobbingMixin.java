package com.sunclient.mixin;

import com.sunclient.module.Modules;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** View Bobbing: no camera bob while walking. */
@Mixin(GameRenderer.class)
public abstract class ViewBobbingMixin {
    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$bob(CallbackInfo ci) { if (Modules.VIEW_BOBBING.on()) ci.cancel(); }
}
