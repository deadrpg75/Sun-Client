package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractScrollArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The scrollbar in themed menus: a thin rounded bar in the theme's ink instead of the black track. */
@Mixin(AbstractScrollArea.class)
public abstract class ScrollbarMixin {
    @Shadow protected abstract int scrollBarX();
    @Shadow protected abstract int scrollBarY();
    @Shadow protected abstract int scrollerHeight();
    @Shadow protected abstract int contentHeight();

    @Inject(method = "renderScrollbar", at = @At("HEAD"), cancellable = true)
    private void sun$bar(GuiGraphics g, int mouseX, int mouseY, CallbackInfo ci) {
        if (!MenuTheme.drawingThemed()) return;
        AbstractScrollArea a = (AbstractScrollArea) (Object) this;
        if (contentHeight() > a.getHeight()) {
            RenderUtil.G = g;
            int ink = Theme.LIGHT ? Theme.INK : 0xFFFFFF;
            RenderUtil.roundedRect(scrollBarX() + 1.5f, a.getY() + 2, 3, a.getHeight() - 4, 1.5f, Theme.alpha(ink, 0x16));
            RenderUtil.roundedRect(scrollBarX() + 1.5f, scrollBarY() + 2, 3, scrollerHeight() - 4, 1.5f, Theme.alpha(ink, 0x80));
        }
        ci.cancel();
    }
}
