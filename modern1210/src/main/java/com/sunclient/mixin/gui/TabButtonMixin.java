package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Tabs in vanilla menus (Create World: Game / World / More) drew Minecraft's dark tab texture, which made the themed
 * ink text unreadable on Sunrise. In themed menus they're Sun Client buttons instead (the open tab lit).
 */
@Mixin(targets = "net.minecraft.client.gui.components.TabButton")
public abstract class TabButtonMixin {
    @Redirect(method = "renderWidget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void sun$tab(net.minecraft.client.gui.GuiGraphics g, com.mojang.blaze3d.pipeline.RenderPipeline p, ResourceLocation sprite, int x, int y, int w, int h) {
        if (!MenuTheme.drawingThemed()) { g.blitSprite(p, sprite, x, y, w, h); return; }
        AbstractWidget self = (AbstractWidget) (Object) this;
        boolean selected = ((net.minecraft.client.gui.components.TabButton) (Object) this).isSelected();
        RenderUtil.G = g;
        Theme.button(x, y, w, h, selected || self.isHovered(), self.active, -1);
    }

    /** Themed tabs show the lit button only: no second (white) underline under the open tab. */
    @Inject(method = "renderFocusUnderline", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$noUnderline(net.minecraft.client.gui.GuiGraphics g, net.minecraft.client.gui.Font font, int color, CallbackInfo ci) {
        if (MenuTheme.drawingThemed()) ci.cancel();
    }
}
