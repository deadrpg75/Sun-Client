package com.sunclient.mixin.retina;

import com.sunclient.util.Retina;
import com.sunclient.util.RetinaAware;
import net.minecraft.client.gui.GuiScreen;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Retina: menu clicks, scrolls and drags in pixels. */
@Mixin(GuiScreen.class)
public abstract class MixinRetinaGuiScreen implements RetinaAware {
    @Redirect(method = "handleMouseInput", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventX()I", remap = false))
    private int sun$x() { return Retina.px(Mouse.getEventX()); }

    @Redirect(method = "handleMouseInput", at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getEventY()I", remap = false))
    private int sun$y() { return Retina.px(Mouse.getEventY()); }
}
