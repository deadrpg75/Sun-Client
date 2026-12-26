package com.sunclient.mixin;

import com.sunclient.SunClient;
import com.sunclient.module.Modules;
import com.sunclient.util.Stats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts clicks for CPS, and scroll-to-zoom while Telescope is held. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
    @Shadow @Final private Minecraft minecraft;

    @Inject(method = "onButton", at = @At("HEAD"))
    private void sun$click(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        if (action == 1 && minecraft.gui.screen() == null) { Stats.click(com.sunclient.ui.Mouse.button(info.button())); if (com.sunclient.ui.Mouse.button(info.button()) == 0) com.sunclient.module.mods.SunCoach.onClick(); }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void sun$zoomScroll(long window, double dx, double dy, CallbackInfo ci) {
        if (minecraft.gui.screen() == null && Modules.SKYBEAT.onScroll(dy)) { ci.cancel(); return; }
        if (minecraft.gui.screen() != null || !Modules.ZOOM.active || !Modules.ZOOM.scroll.on() || dy == 0) return;
        Modules.ZOOM.extra = Math.max(0.5, Math.min(8, Modules.ZOOM.extra * (dy > 0 ? 1.25 : 0.8)));
        ci.cancel();
    }
}
