package com.vortexclient.mixin.retina;

import com.vortexclient.util.Retina;
import com.vortexclient.util.RetinaAware;
import net.minecraft.client.renderer.EntityRenderer;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Retina: the mouse position passed to menus every frame (hover), in pixels. */
@Mixin(EntityRenderer.class)
public abstract class MixinRetinaEntityRenderer implements RetinaAware {
    @Redirect(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getX()I", remap = false))
    private int vortex$x() { return Retina.px(Mouse.getX()); }

    @Redirect(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getY()I", remap = false))
    private int vortex$y() { return Retina.px(Mouse.getY()); }

    @Redirect(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;getWidth()I", remap = false))
    private int vortex$w() { return Retina.px(Display.getWidth()); }

    @Redirect(method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;getHeight()I", remap = false))
    private int vortex$h() { return Retina.px(Display.getHeight()); }
}
