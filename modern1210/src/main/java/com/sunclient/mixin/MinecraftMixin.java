package com.sunclient.mixin;

import com.sunclient.config.ClientSettings;
import com.sunclient.ui.SunLobby;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The Sun Client title screen replaces the vanilla one (Solar Settings → Title screen). */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow private boolean clientLevelTeardownInProgress;

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen sun$title(Screen screen) {
        // "no screen" without a world: Minecraft would make its own title screen further down (backing out of Create World)
        if (screen == null && !clientLevelTeardownInProgress && Minecraft.getInstance().level == null && ClientSettings.get().titleScreen) return new SunLobby();
        if (screen instanceof TitleScreen && ClientSettings.get().titleScreen) return new SunLobby();
        if (com.sunclient.ui.VideoScreen.replaces(screen)) return com.sunclient.ui.VideoScreen.instead(screen, net.minecraft.client.Minecraft.getInstance().screen);
        if (screen != null && screen.getClass() == net.minecraft.client.gui.screens.PauseScreen.class && ClientSettings.get().radialPause
                && ((net.minecraft.client.gui.screens.PauseScreen) screen).showsPauseMenu()) return new com.sunclient.ui.PauseRadial();
        return screen;
    }

    /** macOS: nothing is drawn to the window while it goes in or out of fullscreen. */
    @org.spongepowered.asm.mixin.injection.Redirect(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen()V"))
    private void sun$toScreen(com.mojang.blaze3d.pipeline.RenderTarget t) { if (com.sunclient.hooks.MacFullscreen.frame((net.minecraft.client.Minecraft) (Object) this)) t.blitToScreen(); }
}
