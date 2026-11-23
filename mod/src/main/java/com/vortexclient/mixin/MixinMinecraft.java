package com.vortexclient.mixin;

import com.vortexclient.module.mods.Performance;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {

    /** Cap the frame rate while the window is not focused. */
    @Inject(method = "getLimitFramerate", at = @At("HEAD"), cancellable = true)
    private void vortex$limitUnfocused(CallbackInfoReturnable<Integer> cir) {
        Performance p = Performance.INSTANCE;
        if (p != null && p.isEnabled() && p.unfocusedFps.getInt() > 0 && !Display.isActive()) {
            cir.setReturnValue(p.unfocusedFps.getInt());
        }
    }

    /** Skip per-frame glGetError() calls, which force a CPU/GPU sync. */
    @Inject(method = "checkGLError", at = @At("HEAD"), cancellable = true)
    private void vortex$skipGlError(String message, CallbackInfo ci) {
        Performance p = Performance.INSTANCE;
        if (p != null && p.isEnabled() && p.skipGlErrorChecks.on()) ci.cancel();
    }
}
