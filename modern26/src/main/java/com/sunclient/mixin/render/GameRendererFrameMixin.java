package com.sunclient.mixin.render;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Cosmetic textures: uploads a slice of the 4K art each frame. */
@Mixin(GameRenderer.class)
public abstract class GameRendererFrameMixin {
    @Inject(method = "render()V", at = @At("HEAD"))
    private void sunclient$cosmeticTextures(CallbackInfo ci) {
        com.sunclient.util.ShaderBench.frame();
        com.sunclient.cosmetic.HiTex.frame();
        com.sunclient.rewind.ReplayScreen.frame();
    }
}
