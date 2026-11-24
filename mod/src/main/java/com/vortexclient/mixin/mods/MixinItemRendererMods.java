package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.LowFire;
import net.minecraft.client.renderer.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Fire: draw the burning overlay lower on the screen. */
@Mixin(net.minecraft.client.renderer.ItemRenderer.class)
public abstract class MixinItemRendererMods {
    @Inject(method = "renderFireInFirstPerson", at = @At("HEAD"))
    private void vortex$fireDown(float pt, CallbackInfo ci) {
        GlStateManager.pushMatrix();
        LowFire m = LowFire.INSTANCE;
        if (m != null && m.isEnabled()) GlStateManager.translate(0, -m.height.getFloat() / 100f, 0);
    }

    @Inject(method = "renderFireInFirstPerson", at = @At("RETURN"))
    private void vortex$fireDone(float pt, CallbackInfo ci) {
        GlStateManager.popMatrix();
    }
}
