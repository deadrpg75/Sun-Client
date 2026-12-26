package com.sunclient.mixin.keys;

import com.sunclient.util.Chords;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Fullscreen and screenshot compare key codes themselves. */
@Mixin(Minecraft.class)
public abstract class MixinChordChecks {
    @Redirect(method = "dispatchKeypresses", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/settings/KeyBinding;getKeyCode()I"), require = 0)
    private int sun$code(KeyBinding k) { return Chords.now(k); }
}
