package com.sunclient.fabric.mixin.perf;

import com.sunclient.fabric.perf.Perf;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MixinPerfTick {
    @Inject(method = "runTick", at = @At("HEAD"), require = 0)
    private void sun$tick(CallbackInfo ci) { Perf.tick++; }
}
