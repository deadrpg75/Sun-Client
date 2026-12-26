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
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", ordinal = 2), require = 0)
    private void sun$lyrics(net.minecraft.client.DeltaTracker delta, CallbackInfo ci) {
        try { Modules.SKYBEAT.words.render(net.minecraft.client.Minecraft.getInstance().getMainRenderTarget()); }
        catch (RuntimeException | LinkageError x) { Modules.failed(Modules.SKYBEAT, x); }
    }
}
