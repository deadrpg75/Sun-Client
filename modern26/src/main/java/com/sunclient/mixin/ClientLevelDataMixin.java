package com.sunclient.mixin;

import com.sunclient.module.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Golden Hour: the time of day your client draws. On 26.x time comes from world clocks, so the client's clocks are shifted. */
@Mixin(net.minecraft.client.ClientClockManager.ClientClockInstance.class)
public abstract class ClientLevelDataMixin {
    @Inject(method = "totalTicks", at = @At("RETURN"), cancellable = true)
    private void sun$time(CallbackInfoReturnable<Long> cir) {
        if (!Modules.TIME.on()) return;
        long real = cir.getReturnValue();
        cir.setReturnValue(real - Math.floorMod(real, 24000L) + Modules.TIME.dayTime());
    }

    @Inject(method = "partialTick", at = @At("RETURN"), cancellable = true)
    private void sun$still(CallbackInfoReturnable<Float> cir) {
        if (Modules.TIME.on()) cir.setReturnValue(0f);
    }
}
