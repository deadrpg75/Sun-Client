package com.vortexclient.mixin.mods;

import com.vortexclient.emote.Emotes;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While an emote plays, mouse movement orbits the emote camera instead of turning you. */
@Mixin(Entity.class)
public abstract class MixinEntityAngles {
    @Inject(method = "setAngles", at = @At("HEAD"), cancellable = true, require = 0)
    private void vortex$orbit(float yaw, float pitch, CallbackInfo ci) {
        if (Emotes.active() && Emotes.isYou((Entity) (Object) this)) {
            Emotes.orbit(yaw, pitch);
            ci.cancel();
        }
    }
}
