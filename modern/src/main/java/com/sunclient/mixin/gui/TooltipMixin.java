package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A tooltip draws on a dark panel, so its text keeps its own light colour on Sunrise. */
@Mixin(net.minecraft.client.gui.GuiGraphics.class)
public abstract class TooltipMixin {
    @Inject(method = "renderTooltip", at = @At("HEAD"))
    private void sun$keepIn(CallbackInfo ci) { MenuTheme.keep++; }

    @Inject(method = "renderTooltip", at = @At("RETURN"))
    private void sun$keepOut(CallbackInfo ci) { MenuTheme.keep--; }
}
