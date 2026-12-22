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

/** Fog Customizer. Applied before other mods' hooks at the same place, so renderers that copy the fog values get ours. */
@Mixin(value = FogRenderer.class, priority = 500)
public abstract class FogMixin {
    @Inject(method = "setupFog", at = @At("RETURN"), require = 0)
    private void sun$fog(Camera camera, int rd, DeltaTracker dt, float dark, ClientLevel level, boolean boss, CallbackInfoReturnable<FogData> cir) {
        Modules.FOG.apply(cir.getReturnValue(), camera.getFogType() != FogType.NONE);
    }
}
