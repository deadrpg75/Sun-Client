package com.vortexclient.fabric.mixin;

import com.vortexclient.event.AttackEntityEvent;
import com.vortexclient.event.EventBus;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The player attacks something (Forge: AttackEntityEvent). */
@Mixin(EntityPlayer.class)
public abstract class MixinFabricEntityPlayer {
    @Inject(method = "attackTargetEntityWithCurrentItem", at = @At("HEAD"), cancellable = true)
    private void sun$attack(Entity target, CallbackInfo ci) {
        if (EventBus.post(new AttackEntityEvent((EntityPlayer) (Object) this, target))) ci.cancel();
    }
}
