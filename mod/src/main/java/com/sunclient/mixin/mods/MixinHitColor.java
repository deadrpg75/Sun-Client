package com.sunclient.mixin.mods;

import com.sunclient.module.mods.HitColor;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Sunburn (hit colour): the first four FloatBuffer.put calls in setBrightness are the hurt tint (1, 0, 0, 0.3). */
@Mixin(RendererLivingEntity.class)
public abstract class MixinHitColor {
    @ModifyArg(method = "setBrightness", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 0, remap = false), require = 0)
    private float sun$red(float v) { return HitColor.component(0, v); }

    @ModifyArg(method = "setBrightness", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 1, remap = false), require = 0)
    private float sun$green(float v) { return HitColor.component(1, v); }

    @ModifyArg(method = "setBrightness", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 2, remap = false), require = 0)
    private float sun$blue(float v) { return HitColor.component(2, v); }

    @ModifyArg(method = "setBrightness", at = @At(value = "INVOKE", target = "Ljava/nio/FloatBuffer;put(F)Ljava/nio/FloatBuffer;", ordinal = 3, remap = false), require = 0)
    private float sun$alpha(float v) { return HitColor.component(3, v); }
}
