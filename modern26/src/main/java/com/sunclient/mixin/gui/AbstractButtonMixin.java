package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla buttons as Sun Client buttons (rounded, with the sun beam on hover; keyboard focus lights it too, a mouse click's leftover focus does not) in themed menus. */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
    @Inject(method = "extractDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void sun$button(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!MenuTheme.drawingThemed()) return;
        AbstractWidget w = (AbstractWidget) (Object) this;
        RenderUtil.G = g;
        Theme.button(w.getX(), w.getY(), w.getWidth(), w.getHeight(), w.isHovered() || (w.isFocused() && net.minecraft.client.Minecraft.getInstance().getLastInputType().isKeyboard()), w.active, -1);
        ci.cancel();
    }
}
