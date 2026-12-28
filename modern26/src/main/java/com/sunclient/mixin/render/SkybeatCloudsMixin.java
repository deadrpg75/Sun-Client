package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skybeat: no clouds in front of its sky. Only what the world draws; the player's own cloud setting isn't touched. */
@Mixin(Options.class)
public abstract class SkybeatCloudsMixin {
    @Inject(method = "getCloudStatus", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$noClouds(CallbackInfoReturnable<CloudStatus> cir) {
        if (Modules.SKYBEAT != null && Modules.SKYBEAT.hidesClouds()) cir.setReturnValue(CloudStatus.OFF);
    }
}
