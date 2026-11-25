package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.Skybeat;
import net.minecraft.client.renderer.RenderGlobal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skybeat: the patterned sky (under the sun / moon / stars) and the player, drawn after the vanilla sky so terrain and clouds pass in front. */
@Mixin(RenderGlobal.class)
public abstract class MixinRenderGlobalSky {
    /** Just before the sun texture is bound: the patterned sky goes under the sun, moon and stars. */
    @Inject(method = "renderSky(FI)V", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/texture/TextureManager;bindTexture(Lnet/minecraft/util/ResourceLocation;)V"), require = 0)
    private void vortex$skybeatDome(float partialTicks, int pass, CallbackInfo ci) {
        Skybeat.renderDome(partialTicks);
    }

    @Inject(method = "renderSky(FI)V", at = @At("RETURN"), require = 0)
    private void vortex$skybeat(float partialTicks, int pass, CallbackInfo ci) {
        Skybeat.renderSky(partialTicks);
    }
}
