package com.sunclient.mixin;

import com.sunclient.module.Modules;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Better Sounds: a volume per kind of sound. */
@Mixin(SoundEngine.class)
public abstract class SoundVolumeMixin {
    @Inject(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$volume(SoundInstance s, CallbackInfoReturnable<Float> cir) {
        if (!Modules.BETTER_SOUNDS.on()) return;
        float k = Modules.BETTER_SOUNDS.factor(s.getIdentifier().getPath());
        if (k != 1f) cir.setReturnValue(Math.min(1f, cir.getReturnValueF() * k));
    }
}
