package com.vortexclient.mixin.retina;

import com.vortexclient.util.Retina;
import net.minecraft.client.gui.GuiChat;
import org.lwjgl.input.Mouse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Retina: hovering and clicking links in chat. */
@Mixin(GuiChat.class)
public abstract class MixinRetinaGuiChat {
    @Redirect(method = {"mouseClicked", "drawScreen"}, at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getX()I", remap = false))
    private int vortex$x() { return Retina.px(Mouse.getX()); }

    @Redirect(method = {"mouseClicked", "drawScreen"}, at = @At(value = "INVOKE", target = "Lorg/lwjgl/input/Mouse;getY()I", remap = false))
    private int vortex$y() { return Retina.px(Mouse.getY()); }
}
