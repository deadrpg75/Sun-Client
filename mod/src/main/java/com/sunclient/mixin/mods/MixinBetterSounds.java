package com.sunclient.mixin.mods;

import com.sunclient.module.mods.BetterSounds;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.audio.SoundManager;
import net.minecraft.client.audio.SoundPoolEntry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Better Sounds: scales each sound's volume by its kind. */
@Mixin(SoundManager.class)
public abstract class MixinBetterSounds {
    @Inject(method = "getNormalizedVolume", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$volume(ISound sound, SoundPoolEntry entry, SoundCategory cat, CallbackInfoReturnable<Float> cir) {
        float f = BetterSounds.factor(sound.getSoundLocation().getResourcePath());
        if (f != 1f) cir.setReturnValue(Math.max(0f, Math.min(1f, cir.getReturnValue() * f)));
    }
}
