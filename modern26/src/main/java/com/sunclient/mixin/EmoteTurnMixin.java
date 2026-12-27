package com.sunclient.mixin;

import com.sunclient.emote.Emotes;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While an emote plays, mouse movement orbits the emote camera instead of turning you. */
@Mixin(Entity.class)
public abstract class EmoteTurnMixin {
    @Inject(method = "turn", at = @At("HEAD"), cancellable = true)
    private void sun$orbit(double yaw, double pitch, CallbackInfo ci) {
        if (!Emotes.active() || !Emotes.isYou((Entity) (Object) this)) return;
        Emotes.orbit(yaw, pitch);
        ci.cancel();
    }
}
