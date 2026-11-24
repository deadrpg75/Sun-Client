package com.vortexclient.mixin;

import com.vortexclient.gui.RenderUtil;
import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.Gui;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Light themes: tooltips in vanilla menus become light cards, so their (recoloured) text stays readable. */
@Mixin(Gui.class)
public abstract class MixinGui {
    @Inject(method = "drawGradientRect", at = @At("HEAD"), cancellable = true)
    private void vortex$tooltip(int left, int top, int right, int bottom, int startColor, int endColor, CallbackInfo ci) {
        if (!Theme.remapActive) return;
        if (startColor == 0xF0100010 && endColor == 0xF0100010) {          // tooltip fill
            ci.cancel();
            RenderUtil.rect(left, top, right - left, bottom - top, Theme.SURFACE_HI);
        } else if (startColor == 0x505000FF && endColor == 0x5028007F) {   // tooltip border
            ci.cancel();
            RenderUtil.rect(left, top, right - left, bottom - top, Theme.LINE);
        }
    }
}
