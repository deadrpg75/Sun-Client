package com.sunclient.mixin.render;

import com.sunclient.hooks.PipRate;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Solar Flare -> Minimap refresh rate: a picture drawn into its own texture on the HUD (minimap mods) keeps its last
 * texture until the refresh interval has passed, instead of being redrawn on every frame.
 */
@Mixin(PictureInPictureRenderer.class)
public abstract class PipRateMixin {
    @Unique private long sun$drawn;

    @Inject(method = "textureIsReadyToBlit", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$reuse(PictureInPictureRenderState state, CallbackInfoReturnable<Boolean> cir) {
        long now = System.nanoTime();
        if (PipRate.reuse(now, sun$drawn)) { cir.setReturnValue(true); return; }
        sun$drawn = now;
    }
}
