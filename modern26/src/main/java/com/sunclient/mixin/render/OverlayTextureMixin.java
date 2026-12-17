package com.sunclient.mixin.render;

import com.mojang.renderpearl.api.textures.GpuTexture;
import com.sunclient.hooks.OverlayTextureHook;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sunburn: keeps the overlay texture open so the hurt colour can be repainted (OverlayTextureHook). */
@Mixin(OverlayTexture.class)
public abstract class OverlayTextureMixin {
    @Redirect(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/textures/GpuTexture;close()V"), require = 0)
    private void sun$keep(GpuTexture texture) { OverlayTextureHook.texture = texture; }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void sun$paint(CallbackInfo ci) { OverlayTextureHook.repaint(); }
}
