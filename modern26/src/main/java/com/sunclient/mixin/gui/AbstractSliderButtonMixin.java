package com.sunclient.mixin.gui;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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

    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 0))
    private void sun$track(GuiGraphicsExtractor g, RenderPipeline p, Identifier sprite, int x, int y, int w, int h, int color) {
        if (!MenuTheme.drawingThemed()) { g.blitSprite(p, sprite, x, y, w, h, color); return; }
        AbstractWidget self = (AbstractWidget) (Object) this;
        RenderUtil.G = g;
        Theme.button(x, y, w, h, self.isHoveredOrFocused(), self.active, (float) value);
    }

    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIIII)V", ordinal = 1))
    private void sun$handle(GuiGraphicsExtractor g, RenderPipeline p, Identifier sprite, int x, int y, int w, int h, int color) {
        if (!MenuTheme.drawingThemed()) g.blitSprite(p, sprite, x, y, w, h, color);
    }
}
