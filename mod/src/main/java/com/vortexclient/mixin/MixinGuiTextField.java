package com.vortexclient.mixin;

import com.vortexclient.gui.RenderUtil;
import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiTextField;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Text boxes (world name, server address, chat-less fields) as rounded theme fields instead of black boxes. */
@Mixin(GuiTextField.class)
public abstract class MixinGuiTextField {
    @Redirect(method = "drawTextBox", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiTextField;drawRect(IIIII)V"))
    private void vortex$rect(int left, int top, int right, int bottom, int color) {
        if (color == -6250336) {          // the grey border, drawn one pixel larger
            RenderUtil.roundedRect(left, top, right - left, bottom - top, 3, Theme.LINE);
        } else if (color == -16777216) {  // the black fill
            RenderUtil.roundedRect(left, top, right - left, bottom - top, 2.5f, Theme.LIGHT ? Theme.SURFACE_HI : Theme.SURFACE_LO);
        } else {
            Gui.drawRect(left, top, right, bottom, color);
        }
    }
}
