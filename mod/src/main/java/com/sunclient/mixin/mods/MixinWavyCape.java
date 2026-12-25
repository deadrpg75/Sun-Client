package com.sunclient.mixin.mods;

import com.sunclient.module.mods.WavyCapes;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.LayerCape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Wavy Capes: draws the cape as bending strips instead of vanilla's single box. */
@Mixin(LayerCape.class)
public abstract class MixinWavyCape {
    @Inject(method = "doRenderLayer(Lnet/minecraft/client/entity/AbstractClientPlayer;FFFFFFF)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$wavy(AbstractClientPlayer p, float swing, float swingAmt, float pt, float age, float yaw, float pitch, float scale, CallbackInfo ci) {
        if (!WavyCapes.on()) return;
        WavyCapes.INSTANCE.render(p, pt);
        ci.cancel();
    }

    /** Vanilla's cape hangs clear of Sun Client wings. */
    @org.spongepowered.asm.mixin.injection.Inject(method = "doRenderLayer(Lnet/minecraft/client/entity/AbstractClientPlayer;FFFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;pushMatrix()V", shift = At.Shift.AFTER), require = 0)
    private void sun$out(AbstractClientPlayer p, float swing, float swingAmt, float pt, float age, float yaw, float pitch, float scale, CallbackInfo ci) {
        net.minecraft.client.renderer.GlStateManager.translate(0, 0, com.sunclient.cosmetic.LayerCosmetics.capeOut(p));
    }
}
