package com.sunclient.fabric.mixin;

import com.sunclient.event.EventBus;
import com.sunclient.event.RenderGameOverlayEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngame;
import net.minecraft.client.gui.ScaledResolution;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The HUD: crosshair Pre (cancel = Sun Client draws its own) and the whole HUD Post (Forge: GuiIngameForge). */
@Mixin(GuiIngame.class)
public abstract class MixinFabricGuiIngame {
    @Shadow @Final private Minecraft mc;
    @Shadow protected abstract boolean showCrosshair();

    @org.spongepowered.asm.mixin.Unique private float sun$pt;

    /** After the switch to 2D drawing (as on Forge), or whatever a mod draws here lands off screen. */
    @Inject(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;setupOverlayRendering()V", shift = At.Shift.AFTER))
    private void sun$begin(float pt, CallbackInfo ci) {
        sun$pt = pt;
        EventBus.post(new RenderGameOverlayEvent.Pre(pt, new ScaledResolution(mc), RenderGameOverlayEvent.ElementType.ALL));
    }

    @Redirect(method = "renderGameOverlay", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiIngame;showCrosshair()Z"))
    private boolean sun$crosshair(GuiIngame gui) {
        if (!showCrosshair()) return false;
        return !EventBus.post(new RenderGameOverlayEvent.Pre(sun$pt, new ScaledResolution(mc), RenderGameOverlayEvent.ElementType.CROSSHAIRS));
    }

    @Inject(method = "renderGameOverlay", at = @At("RETURN"))
    private void sun$after(float pt, CallbackInfo ci) {
        EventBus.post(new RenderGameOverlayEvent.Post(pt, new ScaledResolution(mc), RenderGameOverlayEvent.ElementType.ALL));
    }
}
