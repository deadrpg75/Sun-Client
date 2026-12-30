package com.sunclient.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Afterglow: grabs each finished frame right before it is shown. */
@Mixin(Minecraft.class)
public abstract class AfterglowMixin {
    /** Freeze recorder: a time stamp per frame. */
    @Inject(method = "runTick", at = @At("HEAD"), require = 0)
    private void sun$freezeLog(boolean advance, CallbackInfo ci) {
        Minecraft mc = (Minecraft) (Object) this;
        com.sunclient.util.FreezeLog.frame(mc.screen, mc.level != null);
    }

    @Inject(method = "runTick", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=updateDisplay"), require = 0)
    private void sun$grab(CallbackInfo ci) {
        com.sunclient.util.AutoTest.frameDone();
        try { com.sunclient.hooks.AfterglowGrab.frame(); } catch (Throwable t) { com.sunclient.SunClient.LOG.warn("Afterglow: {}", t.toString()); }
    }
}
