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
    // 26.x: the two fire quads are built in a lambda inside submitFire (translate on a Matrix4f), coloured white at 0.9 alpha
    @ModifyArg(method = "lambda$submitFire$0", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4f;translate(FFF)Lorg/joml/Matrix4f;"), index = 1, require = 0)
    private static float sun$lowFire(float y) {
        return Modules.LOW_FIRE.on() ? y - Modules.LOW_FIRE.height.f() : y;
    }

    @ModifyConstant(method = "buildFireQuad", constant = @Constant(intValue = -436207617))
    private static int sun$fireAlpha(int color) {
        return Modules.LOW_FIRE.on() ? ((int) (Modules.LOW_FIRE.opacity.f() * 255) << 24) | 0xFFFFFF : color;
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
