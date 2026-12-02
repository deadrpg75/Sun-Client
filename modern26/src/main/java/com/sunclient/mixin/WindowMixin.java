package com.sunclient.mixin;

import com.mojang.blaze3d.platform.Window;
import com.sunclient.config.ClientSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Retina on 26.x: Minecraft asks SDL for a high pixel density window (flag 0x2000 = SDL_WINDOW_HIGH_PIXEL_DENSITY),
 * which renders at 2x on Retina Macs. With Retina off in Solar Settings the flag is dropped, so the game renders at 1x
 * (macOS scales it up) for much more FPS.
 */
@Mixin(Window.class)
public abstract class WindowMixin {
    private static final long HIGH_PIXEL_DENSITY = 0x2000L;

    @ModifyArg(method = "createWindow", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"), index = 3)
    private long sun$density(long flags) {
        if (!System.getProperty("os.name", "").startsWith("Mac")) return flags;
        // 2x only for Retina "Full": switching between 1x menus and a 2x world isn't done on SDL yet, so "Menus only"
        // keeps the faster 1x everywhere for now
        boolean retina = ClientSettings.peekRetina() && !ClientSettings.peekLowResWorld() && !Boolean.getBoolean("sunclient.oneX");
        com.sunclient.SunClient.LOG.info("Retina: window at {}", retina ? "2x" : "1x");
        return retina ? flags : flags & ~HIGH_PIXEL_DENSITY;
    }
}
