package com.sunclient.mixin.mods;

import com.sunclient.util.ModelBatch;
import net.minecraft.client.renderer.OpenGlHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers the light an entity is drawn with, for grouped armour (see ModelBatch). */
@Mixin(OpenGlHelper.class)
public abstract class MixinArmourLight {
    @Inject(method = "setLightmapTextureCoords", require = 0, at = @At("HEAD"))
    private static void sun$light(int unit, float x, float y, CallbackInfo ci) {
        if (unit == OpenGlHelper.lightmapTexUnit) ModelBatch.lightmap(x, y);
    }
}
