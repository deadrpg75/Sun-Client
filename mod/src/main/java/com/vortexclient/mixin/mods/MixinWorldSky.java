package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.Skybeat;
import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skybeat: tints the sky dome and clouds toward the album / theme colour. */
@Mixin(World.class)
public abstract class MixinWorldSky {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true, require = 0)
    private void vortex$skyColor(Entity entity, float partialTicks, CallbackInfoReturnable<Vec3> cir) {
        Vec3 c = cir.getReturnValue();
        if (c != null) cir.setReturnValue(Skybeat.skyColor(c));
    }

    @Inject(method = "getCloudColour", at = @At("RETURN"), cancellable = true, require = 0)
    private void vortex$cloudColor(float partialTicks, CallbackInfoReturnable<Vec3> cir) {
        Vec3 c = cir.getReturnValue();
        if (c != null) cir.setReturnValue(Skybeat.cloudColor(c));
    }
}
