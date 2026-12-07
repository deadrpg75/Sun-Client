package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.SunCoach;
import net.minecraft.client.network.NetHandlerPlayClient;
import net.minecraft.network.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sun Coach: sees the sprint start / stop packets you send, to know which of your hits had sprint knockback. */
@Mixin(NetHandlerPlayClient.class)
public abstract class MixinCoachPackets {
    @Inject(method = "addToSendQueue", at = @At("HEAD"))
    private void sun$sent(Packet<?> packet, CallbackInfo ci) {
        SunCoach.onPacketSent(packet);
    }
}
