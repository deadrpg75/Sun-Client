package com.sunclient.mixin.gui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Vanilla sliders: a themed button with a thin track and knob along the bottom (as on 1.8.9). */
@Mixin(AbstractSliderButton.class)
public abstract class AbstractSliderButtonMixin {
    @Shadow protected double value;

    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 0))
    private void sun$track(GuiGraphics g, RenderPipeline p, Identifier sprite, int x, int y, int w, int h, int color) {
        if (!MenuTheme.drawingThemed()) { g.blitSprite(p, sprite, x, y, w, h, color); return; }
        AbstractWidget self = (AbstractWidget) (Object) this;
        RenderUtil.G = g;
        Theme.button(x, y, w, h, self.isHoveredOrFocused(), self.active, (float) value);
    }

    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 1))
    private void sun$handle(GuiGraphics g, RenderPipeline p, Identifier sprite, int x, int y, int w, int h, int color) {
        if (!MenuTheme.drawingThemed()) g.blitSprite(p, sprite, x, y, w, h, color);
    }
}
