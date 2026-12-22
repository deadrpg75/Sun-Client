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
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.state.LightmapRenderState;

/** Daylight: the lightmap is computed as if you had night vision. */
@Mixin(LightmapRenderStateExtractor.class)
public abstract class LightTextureMixin {
    @Shadow private boolean needsUpdate;
    @Unique private boolean sun$was;

    /** Switching Daylight always redraws the light map, also when another mod skips updates it thinks change nothing. */
    @Inject(method = "extract", at = @At("HEAD"))
    private void sun$refresh(LightmapRenderState state, float partial, CallbackInfo ci) {
        boolean on = Modules.FULLBRIGHT.on();
        if (on != sun$was) { sun$was = on; needsUpdate = true; }
    }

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
