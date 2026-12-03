package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Motion Blur on 26.x: joins the post effects the game renders after the world each frame. */
@Mixin(GameRenderer.class)
public abstract class GameRendererPostMixin {
    @Shadow @Final private List<Identifier> requestedPostEffects;

    @Inject(method = "update", at = @At("TAIL"))
    private void sun$motionBlur(DeltaTracker delta, CallbackInfo ci) {
        Modules.MOTION_BLUR.request(requestedPostEffects);
        net.minecraft.resources.Identifier glass = com.sunclient.ui.Glass.effect();
        if (glass != null) requestedPostEffects.add(glass);
    }
}
