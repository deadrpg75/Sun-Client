package com.sunclient.mixin.render;

import com.sunclient.rewind.Tape;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rewind: a death falls over at the speed of the replay, not in steps of the running game. */
@Mixin(LivingEntityRenderer.class)
public abstract class RewindDeathMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("TAIL"))
    private void sunclient$death(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
        if (entity.deathTime > 0 && Tape.DEATH.containsKey(entity.getId())) state.deathTime = Tape.DEATH.get(entity.getId());
    }
}
