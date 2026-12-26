package com.sunclient.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.module.Modules;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Low Fire (lower, see-through burning overlay) and Small Totem (smaller pop animation). */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
    @ModifyArg(method = "renderFire", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V"), index = 1)
    private static float sun$lowFire(float y) {
        return Modules.LOW_FIRE.on() ? y - Modules.LOW_FIRE.height.f() : y;
    }

    @ModifyConstant(method = "renderFire", constant = @Constant(floatValue = 0.9F))
    private static float sun$fireAlpha(float a) {
        return Modules.LOW_FIRE.on() ? Modules.LOW_FIRE.opacity.f() : a;
    }

    @Inject(method = "renderItemActivationAnimation", at = @At("HEAD"), cancellable = true)
    private void sun$hideTotem(CallbackInfo ci) {
        if (Modules.SMALL_TOTEM.on() && Modules.SMALL_TOTEM.hide.on()) ci.cancel();
    }

    @Redirect(method = "renderItemActivationAnimation", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private void sun$smallTotem(PoseStack pose, float x, float y, float z) {
        float k = Modules.SMALL_TOTEM.on() ? Modules.SMALL_TOTEM.scale.f() : 1f;
        pose.scale(x * k, y * k, z * k);
    }
}
