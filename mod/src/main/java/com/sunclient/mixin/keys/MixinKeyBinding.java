package com.sunclient.mixin.keys;

import com.sunclient.util.Chords;
import net.minecraft.client.settings.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Bindings with two keys: a press that completes a pair goes to that binding only. */
@Mixin(KeyBinding.class)
public abstract class MixinKeyBinding {
    @Inject(method = "onTick", at = @At("HEAD"), cancellable = true)
    private static void sun$press(int code, CallbackInfo ci) { if (Chords.pressed(code)) ci.cancel(); }

    @Inject(method = "setKeyBindState", at = @At("HEAD"), cancellable = true)
    private static void sun$state(int code, boolean down, CallbackInfo ci) { if (Chords.state(code, down)) ci.cancel(); }
}
