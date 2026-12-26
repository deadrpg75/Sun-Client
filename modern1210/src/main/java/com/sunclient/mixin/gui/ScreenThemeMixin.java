package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import com.sunclient.ui.RenderUtil;
import com.sunclient.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
    @Shadow protected abstract void renderBlurredBackground(GuiGraphics g);      // the game's own way to ask for blur, which other mods listen to

    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("HEAD"))
    private void sun$begin(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) {
        MenuTheme.active = MenuTheme.themed((Screen) (Object) this);
        MenuTheme.keep = MenuTheme.list = 0;
        sun$scene = false;
    }

    /** After the first new layer, so the world and the HUD are both behind the blur. */
    @Inject(method = "renderWithTooltipAndSubtitles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;nextStratum()V", ordinal = 0, shift = At.Shift.AFTER))
    private void sun$blur(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) {
        if (com.sunclient.module.Modules.MENU_BLUR.wants((Screen) (Object) this)) {
            try { renderBlurredBackground(g); } catch (IllegalStateException already) { }      // once per frame at most
        }
    }

    @Inject(method = "renderWithTooltipAndSubtitles", at = @At("RETURN"))
    private void sun$end(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) {
        MenuTheme.active = false;
    }

    @Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
    private void sun$background(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) {
        if (!MenuTheme.themed((Screen) (Object) this)) return;
        RenderUtil.G = g;
        if (com.sunclient.ui.Radial.applies((Screen) (Object) this)) { }      // it draws its own
        else if (Minecraft.getInstance().level == null) Theme.backdrop(width, height);
        else Theme.worldBackground(width, height);     // the game stays visible behind menus
        ci.cancel();
    }

    /** The option menus branch out of a hub instead (ui/Radial). */
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void sun$branches(GuiGraphics g, int mx, int my, float pt, CallbackInfo ci) {
        if (!com.sunclient.ui.Radial.applies((Screen) (Object) this)) return;
        com.sunclient.ui.Radial.draw((Screen) (Object) this, g, mx, my);
        ci.cancel();
    }

    /** Loading and "Connecting…" screens draw the panorama, a blur and a dark sheet themselves: the scene replaces all three. */
    @org.spongepowered.asm.mixin.Unique private boolean sun$scene;

    @Inject(method = "renderPanorama", at = @At("HEAD"), cancellable = true)
    private void sun$panorama(GuiGraphics g, float f, CallbackInfo ci) {
        if (!MenuTheme.themed((Screen) (Object) this)) return;
        RenderUtil.G = g;
        Theme.backdrop(width, height);
        sun$scene = true;
        ci.cancel();
    }

    @Inject(method = "renderBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void sun$noBlur(GuiGraphics g, CallbackInfo ci) { if (sun$scene) ci.cancel(); }

    @Inject(method = "renderMenuBackground(Lnet/minecraft/client/gui/GuiGraphics;)V", at = @At("HEAD"), cancellable = true)
    private void sun$noSheet(GuiGraphics g, CallbackInfo ci) { if (sun$scene) ci.cancel(); }
}
