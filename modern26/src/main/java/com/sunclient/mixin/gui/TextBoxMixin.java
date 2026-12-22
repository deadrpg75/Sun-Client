package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.components.FocusableTextWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Boxed messages ("Connecting…"): the theme's surface instead of black, which the light theme's dark text disappeared on. */
@Mixin(FocusableTextWidget.class)
public abstract class TextBoxMixin {
    @ModifyArg(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), index = 4, require = 0)
    private int sun$surface(int color) { return MenuTheme.active ? (color & 0xFF000000) | (Theme.SURFACE & 0xFFFFFF) : color; }
}
