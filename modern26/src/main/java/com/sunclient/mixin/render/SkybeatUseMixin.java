package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skybeat: right-click on the player in the sky uses its buttons (and isn't passed on to the game). */
@Mixin(Minecraft.class)
public abstract class SkybeatUseMixin {
    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$skybeatClick(CallbackInfo ci) {
        if (Modules.SKYBEAT.onRightMouse()) ci.cancel();
    }
}
