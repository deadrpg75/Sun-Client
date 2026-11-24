package com.vortexclient.mixin.retina;

import com.vortexclient.util.Retina;
import com.vortexclient.util.RetinaAware;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Retina: menu clicks, scrolls and drags in pixels. */
@Mixin(GuiScreen.class)
public abstract class MixinRetinaGuiScreen implements RetinaAware {
    @Redirect(method = "handleMouseInput", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventX()I", remap = false))
    private int vortex$x() { return Retina.px(Mouse.getEventX()); }

    @Redirect(method = "handleMouseInput", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventY()I", remap = false))
    private int vortex$y() { return Retina.px(Mouse.getEventY()); }
}
