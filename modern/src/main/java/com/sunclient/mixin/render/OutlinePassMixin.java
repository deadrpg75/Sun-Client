package com.sunclient.mixin.render;

import com.sunclient.hooks.FramePasses;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The picture with the outlines of glowing entities is only laid over the world when something glows. */
@Mixin(LevelRenderer.class)
public abstract class OutlinePassMixin {
    @Shadow @Final private LevelRenderState levelRenderState;

    @Inject(method = "addMainPass", at = @At("HEAD"), require = 0)
    private void sun$glowing(CallbackInfo ci) { FramePasses.glowing = levelRenderState.haveGlowingEntities; }

    @Inject(method = "doEntityOutline", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$outline(CallbackInfo ci) { if (FramePasses.on && !FramePasses.glowing) ci.cancel(); }
}
