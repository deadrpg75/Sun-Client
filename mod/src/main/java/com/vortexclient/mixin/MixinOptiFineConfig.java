package com.vortexclient.mixin;

import com.vortexclient.util.MacFullscreen;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * OptiFine's Config re-applies window settings after the window exists: setResizable(false) then (true), and
 * setFullscreen. On current macOS those abort the game (window changes off the main thread), so on Mac they
 * are skipped. The window is already resizable, and fullscreen goes through {@link MacFullscreen}.
 * Lives in the optional mixins.vortex.optifine.json, so it is ignored when OptiFine isn't installed.
 */
@Pseudo
@Mixin(targets = "Config", remap = false)
public abstract class MixinOptiFineConfig {
    @Redirect(method = {"checkDisplaySettings", "checkDisplayMode"}, require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;setResizable(Z)V", remap = false))
    private static void vortex$setResizable(boolean resizable) {
        // macOS: aborts off the main thread; Windows borderless: would put a resize frame back on the window
        if (!MacFullscreen.isMac() && !com.vortexclient.util.WinFullscreen.isOn()) Display.setResizable(resizable);
    }

    @Redirect(method = "checkDisplayMode", require = 0, remap = false,
            at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;setFullscreen(Z)V", remap = false))
    private static void vortex$setFullscreen(boolean fullscreen) throws org.lwjgl.LWJGLException {
        if (MacFullscreen.isMac()) MacFullscreen.set(fullscreen);
        else if (com.vortexclient.util.WinFullscreen.active()) com.vortexclient.util.WinFullscreen.set(fullscreen);
        else Display.setFullscreen(fullscreen);
    }
}
