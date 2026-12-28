package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skybeat's lyrics: after the whole world is drawn, while its depth is still there, and before the hand. */
@Mixin(GameRenderer.class)
public abstract class SkybeatLyricsMixin {
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private com.mojang.blaze3d.pipeline.RenderTarget mainRenderTarget;

    @Inject(method = "render3dHud", at = @At("HEAD"), require = 0)
    private void sun$lyrics(CallbackInfo ci) {
        try { Modules.SKYBEAT.words.render(mainRenderTarget); com.sunclient.hooks.WorldTarget.keep(); }
        catch (RuntimeException | LinkageError x) { Modules.failed(Modules.SKYBEAT, x); }
    }
}
