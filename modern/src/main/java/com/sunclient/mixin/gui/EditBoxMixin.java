package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A text field draws on a dark panel, so its text keeps its own light colour on Sunrise. */
@Mixin(net.minecraft.client.gui.components.EditBox.class)
public abstract class EditBoxMixin {
    @Inject(method = "renderWidget", at = @At("HEAD"))
    private void sun$keepIn(CallbackInfo ci) { MenuTheme.keep++; }

    /** The placeholder ("Leave blank for a random seed") is dark grey on a black field: light grey instead. */
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "renderWidget", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"), index = 1)
    private net.minecraft.network.chat.Component sun$hint(net.minecraft.network.chat.Component hint) {
        return hint.copy().withStyle(net.minecraft.ChatFormatting.GRAY);
    }

    @Inject(method = "renderWidget", at = @At("RETURN"))
    private void sun$keepOut(CallbackInfo ci) { MenuTheme.keep--; }
}
