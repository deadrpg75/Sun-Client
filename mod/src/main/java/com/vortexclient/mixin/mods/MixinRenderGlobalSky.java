package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.Skybeat;
import net.minecraft.client.renderer.RenderGlobal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skybeat: the sky player is drawn right after the vanilla sky, so terrain and clouds pass in front of it. */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobalSky {
    @Inject(method = "renderSky(FI)V", at = @At("RETURN"), require = 0)
    private void vortex$skybeat(float partialTicks, int pass, CallbackInfo ci) {
        Skybeat.renderSky(partialTicks);
    }
}
