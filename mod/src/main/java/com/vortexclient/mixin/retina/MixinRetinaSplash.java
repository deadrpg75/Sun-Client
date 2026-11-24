package com.vortexclient.mixin.retina;

import com.vortexclient.util.Retina;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Retina: Forge's loading screen fills the window instead of its bottom-left quarter. */
@Pseudo
@Mixin(targets = "net.minecraftforge.fml.client.SplashProgress$3", remap = false)
public abstract class MixinRetinaSplash {
    @Redirect(method = {"run", "clearGL"}, require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;getWidth()I", remap = false))
    private int vortex$w() { return Retina.px(Display.getWidth()); }

    @Redirect(method = {"run", "clearGL"}, require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;getHeight()I", remap = false))
    private int vortex$h() { return Retina.px(Display.getHeight()); }
}
