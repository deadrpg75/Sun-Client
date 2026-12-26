package com.sunclient.mixin.access;

import net.minecraft.client.settings.KeyBinding;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Presses of a binding with two keys are counted by Sun Client (util/Chords). */
@Mixin(KeyBinding.class)
public interface AccessorKeyBinding {
    @Accessor("pressTime") int sun$presses();
    @Accessor("pressTime") void sun$presses(int n);
    @Accessor("pressed") void sun$pressed(boolean on);
}
