package com.sunclient.mixin;

import com.sunclient.module.Modules;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Clear Skies: no rain or thunder in the world you see (the server's weather is unchanged). */
@Mixin(Level.class)
public abstract class LevelMixin {
    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void sun$rain(float f, CallbackInfoReturnable<Float> cir) {
        if (Modules.WEATHER.on() && (Object) this instanceof ClientLevel) cir.setReturnValue(0f);
    }

    @Inject(method = "getThunderLevel", at = @At("HEAD"), cancellable = true)
    private void sun$thunder(float f, CallbackInfoReturnable<Float> cir) {
        if (Modules.WEATHER.on() && (Object) this instanceof ClientLevel) cir.setReturnValue(0f);
    }
}
