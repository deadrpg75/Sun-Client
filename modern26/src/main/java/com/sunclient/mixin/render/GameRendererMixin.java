package com.sunclient.mixin.render;

import com.sunclient.SunClient;
import com.sunclient.module.Modules;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Telescope: zooms by narrowing the field of view. */
@Mixin(Camera.class)          // 26.x: the field of view is worked out by the camera
public abstract class GameRendererMixin {
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void sun$zoom(float partial, CallbackInfoReturnable<Float> cir) {
        if (SunClient.ZOOM == null) return;
        boolean down = SunClient.ZOOM.isDown();
        if (Modules.ZOOM.toggle.on()) down = com.sunclient.util.ZoomToggle.state(down);
        double k = Modules.ZOOM.fovMultiplier(down);
        if (k != 1.0) cir.setReturnValue((float) (cir.getReturnValue() * k));
    }
}
