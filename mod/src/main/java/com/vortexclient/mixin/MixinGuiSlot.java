package com.vortexclient.mixin;

import com.vortexclient.gui.RenderUtil;
import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.Tessellator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** World, server and pack lists: flat slate header/footer bands and a soft panel instead of dirt. */
@Mixin(GuiSlot.class)
public abstract class MixinGuiSlot {
    @Shadow public int width;
    @Shadow public int top;
    @Shadow public int bottom;
    @Shadow public int left;
    @Shadow public int right;

    @Inject(method = "overlayBackground", at = @At("HEAD"), cancellable = true)
    private void vortex$overlay(int startY, int endY, int startAlpha, int endAlpha, CallbackInfo ci) {
        ci.cancel();
        RenderUtil.rect(left, startY, width, endY - startY, Theme.LIST_HEADER);
    }

    @Inject(method = "drawContainerBackground", at = @At("HEAD"), cancellable = true, remap = false)
    private void vortex$container(Tessellator tess, CallbackInfo ci) {
        ci.cancel();
        RenderUtil.rect(left, top, right - left, bottom - top, Theme.LIST_BODY);
    }
}
