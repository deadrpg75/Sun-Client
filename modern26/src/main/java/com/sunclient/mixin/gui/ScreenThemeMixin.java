package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Themed backgrounds for vanilla menus, and the flag that lets their buttons and text follow the theme. */
@Mixin(Screen.class)
public abstract class ScreenThemeMixin {
    @Shadow public int width;
    @Shadow public int height;

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"))
    private void sun$begin(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        MenuTheme.active = MenuTheme.themed((Screen) (Object) this);
        MenuTheme.keep = 0;
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("RETURN"))
    private void sun$end(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        MenuTheme.active = false;
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void sun$background(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        if (!MenuTheme.themed((Screen) (Object) this)) return;
        RenderUtil.G = g;
        if (Minecraft.getInstance().level == null) Theme.backdrop(width, height);
        else Theme.worldBackground(width, height);
        ci.cancel();
    }
}
