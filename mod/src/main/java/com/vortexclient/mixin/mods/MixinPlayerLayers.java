package com.vortexclient.mixin.mods;

import com.vortexclient.emote.EmoteSync;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EnumPlayerModelParts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Emote codes ride on the skin-layer setting; show real layers (yours and other Sun Client players') meanwhile. */
@Mixin(EntityPlayer.class)
public abstract class MixinPlayerLayers {
    @Inject(method = "isWearing", at = @At("HEAD"), cancellable = true, require = 0)
    private void vortex$layers(EnumPlayerModelParts part, CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (!(self instanceof AbstractClientPlayer)) return;
        Boolean b = EmoteSync.wearing((AbstractClientPlayer) self, part);
        if (b != null) cir.setReturnValue(b);
    }
}
