package com.sunclient.mixin.render;

import com.sunclient.hooks.OverlayTextureHook;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sunburn: keeps the overlay texture so the hurt colour can be repainted (OverlayTextureHook). */
@Mixin(OverlayTexture.class)
public abstract class OverlayTextureMixin {
    @Shadow @Final private DynamicTexture texture;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void sun$keep(CallbackInfo ci) {
        OverlayTextureHook.texture = texture;
        OverlayTextureHook.repaint();
    }
}
