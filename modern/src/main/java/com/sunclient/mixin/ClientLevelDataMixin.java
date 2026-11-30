package com.sunclient.mixin;

import com.sunclient.module.Modules;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Golden Hour: the time of day your client draws (sky, light, timelines). */
@Mixin(ClientLevel.ClientLevelData.class)
public abstract class ClientLevelDataMixin {
    @Inject(method = "getDayTime", at = @At("RETURN"), cancellable = true)
    private void sun$time(CallbackInfoReturnable<Long> cir) {
        if (!Modules.TIME.on()) return;
        long real = cir.getReturnValue();
        cir.setReturnValue(real - Math.floorMod(real, 24000L) + Modules.TIME.dayTime());
    }
}
