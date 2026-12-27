package com.sunclient.mixin.render;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.sunclient.module.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.QuadParticleGroup;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Particles → Hide particles near your eyes: a particle that close to the camera counts as out of view. */
@Mixin(QuadParticleGroup.class)
public abstract class ParticleBlockerMixin {
    @WrapOperation(method = "extractRenderState", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/culling/Frustum;pointInFrustum(DDD)Z"))
    private boolean sun$hideNearEyes(Frustum frustum, double x, double y, double z, Operation<Boolean> original, Frustum f, Camera camera, float partial) {
        if (Modules.PARTICLES.hides(x, y, z, camera.position())) return false;
        return original.call(frustum, x, y, z);
    }
}
