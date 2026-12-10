package com.sunclient.mixin.mods;

import com.sunclient.module.mods.GlintColorizer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Glint Colorizer on armour: the purple tint and scroll speed of LayerArmorBase.renderGlint. */
@Mixin(LayerArmorBase.class)
public abstract class MixinArmorGlint {
    @Redirect(method = "renderGlint", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;color(FFFF)V", ordinal = 1), require = 0)
    private void sun$tint(float r, float g, float b, float a) {
        if (GlintColorizer.on() && GlintColorizer.INSTANCE.armour.get()) {
            int c = GlintColorizer.INSTANCE.argb();
            float k = 0.76f;
            GlStateManager.color(((c >> 16) & 255) / 255f * k, ((c >> 8) & 255) / 255f * k, (c & 255) / 255f * k, a);
        } else GlStateManager.color(r, g, b, a);
    }

    @ModifyConstant(method = "renderGlint", constant = @Constant(floatValue = 20.0F), require = 0)
    private float sun$speed(float v) {
        return GlintColorizer.on() && GlintColorizer.INSTANCE.armour.get() ? v * GlintColorizer.INSTANCE.speed.getFloat() / 100f : v;
    }
}
