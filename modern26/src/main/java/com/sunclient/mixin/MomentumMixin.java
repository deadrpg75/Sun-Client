package com.sunclient.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sunclient.module.Modules;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Momentum: the camera rolls a little into strafes (at the start: vanilla returns early unless you were just hit). */
@Mixin(GameRenderer.class)
public abstract class MomentumMixin {
    @Inject(method = "bobHurt", at = @At("HEAD"))
    private void sun$lean(CameraRenderState cam, PoseStack pose, CallbackInfo ci) {
        float r = Modules.MOMENTUM.roll();
        if (r != 0) pose.rotate(Axis.ZP.rotationDegrees(r));
    }
}
