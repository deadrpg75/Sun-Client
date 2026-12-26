package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.world.level.material.FogType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.llamalad7.mixinextras.sugar.Local;

/** Fog Customizer. Applied before other mods' hooks at the same place, so renderers that copy the fog values get ours. */
@Mixin(value = FogRenderer.class, priority = 500)
public abstract class FogMixin {
    @Inject(method = "setupFog", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/fog/FogRenderer;updateBuffer(Ljava/nio/ByteBuffer;ILorg/joml/Vector4f;FFFFFF)V"), require = 0)
    private void sun$fog(Camera camera, int rd, boolean thick, DeltaTracker dt, float dark, ClientLevel level, CallbackInfoReturnable<org.joml.Vector4f> cir, @Local FogData fog) {
        Modules.FOG.apply(fog, camera.getFluidInCamera() != FogType.NONE);
    }
}
