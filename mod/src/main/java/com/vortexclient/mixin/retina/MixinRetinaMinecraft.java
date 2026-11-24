package com.vortexclient.mixin.retina;

import com.vortexclient.util.Retina;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Retina: turn on LWJGL's high-DPI mode and keep Minecraft's window size in pixels. */
@Mixin(Minecraft.class)
public abstract class MixinRetinaMinecraft {
    @Shadow public int displayWidth;
    @Shadow public int displayHeight;

    @Inject(method = "createDisplay", at = @At("HEAD"))
    private void vortex$beforeCreate(CallbackInfo ci) {
        Retina.beforeCreate();
    }

    @Inject(method = "createDisplay", at = @At("RETURN"))
    private void vortex$afterCreate(CallbackInfo ci) {
        if (!Retina.enabled()) return;
        displayWidth = Math.max(1, Retina.px(Display.getWidth()));
        displayHeight = Math.max(1, Retina.px(Display.getHeight()));
    }

    @Redirect(method = "checkWindowResize", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;getWidth()I", remap = false))
    private int vortex$width() { return Retina.px(Display.getWidth()); }

    @Redirect(method = "checkWindowResize", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;getHeight()I", remap = false))
    private int vortex$height() { return Retina.px(Display.getHeight()); }
}
