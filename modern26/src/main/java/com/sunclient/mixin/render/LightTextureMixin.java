package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Daylight: the lightmap is computed as if you had night vision. */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightTextureMixin {
    @Redirect(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/core/Holder;)Z"))
    private boolean sun$nightVision(LocalPlayer player, Holder<MobEffect> effect) {
        if (Modules.FULLBRIGHT.on() && effect == MobEffects.NIGHT_VISION) return true;
        return player.hasEffect(effect);
    }

    @Redirect(method = "extract", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;nightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float sun$scale(LivingEntity entity, float f) {
        if (Modules.FULLBRIGHT.on()) return 1f;
        return GameRenderer.nightVisionScale(entity, f);
    }
}
