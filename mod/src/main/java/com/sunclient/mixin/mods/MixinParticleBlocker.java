package com.sunclient.mixin.mods;

import com.sunclient.module.mods.ParticleChanger;
import net.minecraft.client.particle.EffectRenderer;
import net.minecraft.client.particle.EntityFX;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Particle Changer → Hide particles near your eyes: particles that close to the camera are skipped when drawn. */
@Mixin(EffectRenderer.class)
public abstract class MixinParticleBlocker {
    @Redirect(method = {"renderParticles", "renderLitParticles"}, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/EntityFX;renderParticle(Lnet/minecraft/client/renderer/WorldRenderer;Lnet/minecraft/entity/Entity;FFFFFF)V"))
    private void sun$hideNearEyes(EntityFX fx, WorldRenderer wr, Entity view, float partial, float a, float b, float c, float d, float e) {
        if (ParticleChanger.hides(fx, view, partial)) return;
        fx.renderParticle(wr, view, partial, a, b, c, d, e);
    }
}
