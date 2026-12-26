package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Vanilla buttons as Sun Client buttons (rounded, with the sun beam on hover; keyboard focus lights it too, a mouse click's leftover focus does not) in themed menus. */
@Mixin(AbstractButton.class)
public abstract class AbstractButtonMixin {
    /** A resource pack's own button keeps its light text. */
    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void sun$in(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) { if (MenuTheme.packButtons()) { MenuTheme.keep++; sun$kept = true; } }

    @Inject(method = "renderWidget", at = @At("RETURN"))
    private void sun$out(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) { if (sun$kept) { MenuTheme.keep--; sun$kept = false; } }

    @org.spongepowered.asm.mixin.Unique private boolean sun$kept;

    @org.spongepowered.asm.mixin.injection.Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIIII)V"))
    private void sun$button(GuiGraphics g, com.mojang.blaze3d.pipeline.RenderPipeline pipe, net.minecraft.resources.ResourceLocation sprite, int x, int y, int bw, int bh, int col) {
        if (!MenuTheme.drawingThemed() || MenuTheme.packButtons()) { g.blitSprite(pipe, sprite, x, y, bw, bh, col); return; }
        AbstractWidget w = (AbstractWidget) (Object) this;
        RenderUtil.G = g;
        int gap = MenuTheme.list > 0 ? 1 : 0;
        Theme.button(w.getX(), w.getY() + gap, w.getWidth(), w.getHeight() - 2 * gap, w.isHovered() || (w.isFocused() && net.minecraft.client.Minecraft.getInstance().getLastInputType().isKeyboard()), w.active, -1);
    }
}
