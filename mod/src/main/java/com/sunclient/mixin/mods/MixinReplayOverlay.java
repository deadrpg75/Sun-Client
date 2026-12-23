package com.sunclient.mixin.mods;

import com.sunclient.rewind.ReplayScreen;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.renderer.EntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Rewind replays: no HUD, chat or crosshair (vanilla draws them whenever a screen is open). */
@Mixin(EntityRenderer.class)
public abstract class MixinReplayOverlay {
    @Redirect(method = "updateCameraAndRender", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiIngame;renderGameOverlay(F)V"))
    private void sun$replayOverlay(GuiIngame gui, float partial) {
        if (!ReplayScreen.hiding()) gui.renderGameOverlay(partial);
        else ((EntityRenderer) (Object) this).setupOverlayRendering();     // the 2D projection the replay bar draws in
    }
}
