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
        if (screen != null && screen.getClass() == net.minecraft.client.gui.screens.PauseScreen.class && ClientSettings.get().radialPause
                && ((net.minecraft.client.gui.screens.PauseScreen) screen).showsPauseMenu()) return new com.sunclient.ui.PauseRadial();
        return screen;
    }

    /** macOS: nothing is drawn to the window while it goes in or out of fullscreen. */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;blitToScreen()V"))
    private void sun$toScreen(com.mojang.blaze3d.pipeline.RenderTarget t, com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> blit) {
        if (com.sunclient.hooks.MacFullscreen.frame((net.minecraft.client.Minecraft) (Object) this) && com.sunclient.hooks.FreeFrames.due()) blit.call(t);
    }

    /** The world clears the picture itself: the clear before it is a pass of its own for nothing. */
    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "runTick", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/CommandEncoder;clearColorAndDepthTextures(Lcom/mojang/blaze3d/textures/GpuTexture;ILcom/mojang/blaze3d/textures/GpuTexture;D)V"), require = 0)
    private void sun$clearOnce(com.mojang.blaze3d.systems.CommandEncoder e, com.mojang.blaze3d.textures.GpuTexture color, int c, com.mojang.blaze3d.textures.GpuTexture depth, double d,
                               com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> clear, boolean renderLevel) {
        net.minecraft.client.Minecraft mc = (net.minecraft.client.Minecraft) (Object) this;
        if (com.sunclient.hooks.FramePasses.on && renderLevel && mc.level != null && mc.player != null && mc.isGameLoadFinished() && !mc.noRender) return;
        clear.call(e, color, c, depth, d);
    }
}
