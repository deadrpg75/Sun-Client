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
    @Shadow protected abstract void extractBlurredBackground(GuiGraphicsExtractor g);      // the game's own way to ask for blur, which other mods listen to

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"))
    private void sun$begin(GuiGraphicsExtractor g, CallbackInfo ci) {
        MenuTheme.active = MenuTheme.themed((Screen) (Object) this);
        MenuTheme.keep = MenuTheme.list = 0;
        sun$scene = false;
    }

    /** After the first new layer, so the world and the HUD are both behind the blur. */
    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;nextStratum()V", ordinal = 0, shift = At.Shift.AFTER))
    private void sun$blur(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (com.sunclient.module.Modules.MENU_BLUR.wants((Screen) (Object) this)) {
            try { extractBlurredBackground(g); } catch (IllegalStateException already) { }      // once per frame at most
        }
    }

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("RETURN"))
    private void sun$end(GuiGraphicsExtractor g, CallbackInfo ci) {
        MenuTheme.active = false;
    }

    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void sun$background(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!MenuTheme.themed((Screen) (Object) this)) return;
        RenderUtil.G = g;
        if (com.sunclient.ui.Radial.applies((Screen) (Object) this)) { }      // it draws its own
        else if (Minecraft.getInstance().level == null) Theme.backdrop(width, height);
        else Theme.worldBackground(width, height);     // the game stays visible behind menus
        ci.cancel();
    }

    /** The option menus branch out of a hub instead (ui/Radial). */
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void sun$branches(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!com.sunclient.ui.Radial.applies((Screen) (Object) this)) return;
        com.sunclient.ui.Radial.draw((Screen) (Object) this, g, g.mouseX(), g.mouseY());
        ci.cancel();
    }

    /** Loading and "Connecting…" screens draw the panorama, a blur and a dark sheet themselves: the scene replaces all three. */
    @org.spongepowered.asm.mixin.Unique private boolean sun$scene;

    @Inject(method = "extractPanorama", at = @At("HEAD"), cancellable = true)
    private void sun$panorama(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!MenuTheme.themed((Screen) (Object) this)) return;
        RenderUtil.G = g;
        Theme.backdrop(width, height);
        sun$scene = true;
        ci.cancel();
    }

    @Inject(method = "extractBlurredBackground", at = @At("HEAD"), cancellable = true)
    private void sun$noBlur(GuiGraphicsExtractor g, CallbackInfo ci) { if (sun$scene) ci.cancel(); }

    @Inject(method = "extractMenuBackground(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("HEAD"), cancellable = true)
    private void sun$noSheet(GuiGraphicsExtractor g, CallbackInfo ci) { if (sun$scene) ci.cancel(); }
}
