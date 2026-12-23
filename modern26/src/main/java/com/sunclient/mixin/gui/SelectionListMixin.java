package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lists (keys, options, worlds, servers, packs) in themed menus: a light glass panel on Sunrise, a dark one on Sunset, as on 1.8.9. */
@Mixin(AbstractSelectionList.class)
public abstract class SelectionListMixin {
    @Inject(method = "extractWidgetRenderState", at = @At("HEAD"))
    private void sun$in(CallbackInfo ci) { MenuTheme.list++; }

    @Inject(method = "extractWidgetRenderState", at = @At("RETURN"))
    private void sun$out(CallbackInfo ci) { MenuTheme.list--; }

    @Inject(method = "extractListBackground", at = @At("HEAD"), cancellable = true)
    private void sun$panel(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!MenuTheme.drawingThemed()) return;
        AbstractSelectionList<?> l = (AbstractSelectionList<?>) (Object) this;
        RenderUtil.G = g;
        RenderUtil.rect(l.getX(), l.getY(), l.getWidth(), l.getHeight(), Theme.LIGHT ? Theme.alpha(Theme.SURFACE_HI, 0x70) : 0x40000000);
        ci.cancel();
    }

    @Inject(method = "extractListSeparators", at = @At("HEAD"), cancellable = true)
    private void sun$lines(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!MenuTheme.drawingThemed()) return;
        AbstractSelectionList<?> l = (AbstractSelectionList<?>) (Object) this;
        RenderUtil.G = g;
        int c = Theme.LIGHT ? Theme.alpha(Theme.INK, 0x22) : Theme.alpha(0xFFFFFF, 0x24);
        RenderUtil.rect(l.getX(), l.getY() - 0.5f, l.getWidth(), 0.5f, c);
        RenderUtil.rect(l.getX(), l.getBottom(), l.getWidth(), 0.5f, c);
        ci.cancel();
    }

    /** The chosen row: a soft box with an accent edge (the game's is black, which hides dark text). */
    @Inject(method = "extractSelection", at = @At("HEAD"), cancellable = true)
    private void sun$chosen(GuiGraphicsExtractor g, @org.spongepowered.asm.mixin.injection.Coerce net.minecraft.client.gui.layouts.LayoutElement e, int outline, CallbackInfo ci) {
        if (!MenuTheme.drawingThemed()) return;
        RenderUtil.G = g;
        RenderUtil.roundedRect(e.getX(), e.getY(), e.getWidth(), e.getHeight(), 4, Theme.ACCENT);
        RenderUtil.roundedRect(e.getX() + 1, e.getY() + 1, e.getWidth() - 2, e.getHeight() - 2, 3, 0xFF000000 | Theme.SURFACE_HI);
        ci.cancel();
    }
}
