package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Text fields in themed menus: a rounded box in the theme's surface, accent edge while typing, text and cursor in its ink. */
@Mixin(EditBox.class)
public abstract class EditBoxMixin {
    @Redirect(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void sun$box(GuiGraphics g, com.mojang.blaze3d.pipeline.RenderPipeline p, ResourceLocation sprite, int x, int y, int w, int h) {
        if (!MenuTheme.drawingThemed()) { g.blitSprite(p, sprite, x, y, w, h); return; }
        RenderUtil.G = g;
        boolean typing = ((AbstractWidget) (Object) this).isFocused();
        RenderUtil.roundedRect(x, y, w, h, 4, typing ? Theme.ACCENT : Theme.alpha(Theme.LIGHT ? Theme.INK : 0xFFFFFF, 0x40));
        RenderUtil.roundedRect(x + 1, y + 1, w - 2, h - 2, 3, 0xFF000000 | Theme.SURFACE_HI);
    }

    @ModifyVariable(method = "renderWidget", at = @At("STORE"), ordinal = 2)
    private int sun$ink(int color) { return MenuTheme.remap(color); }

    /** The placeholder is dark grey for a black field: a grey that reads on the themed box instead. */
    @ModifyArg(method = "renderWidget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"), index = 1)
    private Component sun$hint(Component hint) {
        return hint.copy().withStyle(MenuTheme.inkText() ? net.minecraft.ChatFormatting.DARK_GRAY : net.minecraft.ChatFormatting.GRAY);
    }
}
