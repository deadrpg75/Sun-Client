package com.sunclient.mixin;

import com.sunclient.emote.EmoteSync;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Emote codes ride on the skin layer setting; show real layers (yours and other Sun Client players') meanwhile. */
@Mixin(Avatar.class)
public abstract class EmoteLayersMixin {
    @Inject(method = "isModelPartShown", at = @At("HEAD"), cancellable = true)
    private void sun$layers(PlayerModelPart part, CallbackInfoReturnable<Boolean> cir) {
        if (!((Object) this instanceof AbstractClientPlayer p)) return;
        Boolean b = EmoteSync.wearing(p, part);
        if (b != null) cir.setReturnValue(b);
    }
}
