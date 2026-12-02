package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Tabs in vanilla menus (Create World: Game / World / More) drew Minecraft's dark tab texture, which made the themed
 * ink text unreadable on Sunrise. In themed menus they're Sun Client buttons instead (the open tab lit).
 */
@Mixin(targets = "net.minecraft.client.gui.components.tabs.MenuTabBar$MenuTabButton")
public abstract class TabButtonMixin {
    @Redirect(method = "extractWidgetRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void sun$tab(net.minecraft.client.gui.GuiGraphicsExtractor g, com.mojang.renderpearl.api.pipeline.RenderPipeline p, Identifier sprite, int x, int y, int w, int h) {
        if (!MenuTheme.drawingThemed()) { g.blitSprite(p, sprite, x, y, w, h); return; }
        AbstractWidget self = (AbstractWidget) (Object) this;
        boolean selected = ((net.minecraft.client.gui.components.TabButton) (Object) this).isSelected();
        RenderUtil.G = g;
        Theme.button(x, y, w, h, selected || self.isHovered(), self.active, -1);
    }
}
