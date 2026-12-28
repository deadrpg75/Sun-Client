package com.sunclient.mixin;

import com.mojang.blaze3d.platform.Window;
import com.sunclient.config.ClientSettings;
import com.sunclient.hooks.RetinaSwitch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Retina on 26.x: Minecraft asks SDL for a high pixel density window (flag 0x2000 = SDL_WINDOW_HIGH_PIXEL_DENSITY).
 * With Retina off the flag is dropped (1x for good). With Retina on the window stays 2x-capable and RetinaSwitch
 * decides when to render at 1x: then the framebuffer size is held to the window size in points.
 */
@Mixin(Window.class)
public abstract class WindowMixin implements RetinaSwitch.Duck {
    private static final long HIGH_PIXEL_DENSITY = 0x2000L;

    @Shadow public abstract long handle();
    @Shadow private void refreshFramebufferSize() {}
    @Shadow private int framebufferWidth;
    @Shadow private int framebufferHeight;

    /** Retina "Menus only" in a world: the GUI keeps the size it has at 1x, drawn with twice the pixels. */
    @Inject(method = "calculateScale", at = @At("HEAD"), cancellable = true)
    private void sun$scale(int wanted, boolean even, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        if (!com.sunclient.hooks.RetinaSwitch.halfWorld()) return;
        int w = framebufferWidth / 2, h = framebufferHeight / 2, s = 1;
        while (s != wanted && s < w && s < h && w / (s + 1) >= 320 && h / (s + 1) >= 240) s++;
        if (even && s % 2 != 0) s++;
        cir.setReturnValue(s * 2);
    }

    @Override public void sun$refresh() { refreshFramebufferSize(); }

    @ModifyArg(method = "createWindow", at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"), index = 3)
    private long sun$density(long flags) {
        if (Boolean.getBoolean("sun.hidden")) flags |= 0x8L;   // SDL_WINDOW_HIDDEN: unattended test
        if (!RetinaSwitch.mac()) return flags;
        boolean retina = ClientSettings.peekRetina() && !Boolean.getBoolean("sunclient.oneX");
        RetinaSwitch.hiDpiWindow = retina;
        com.sunclient.SunClient.LOG.info("Retina: {}", !retina ? "off (1x)" : ClientSettings.peekLowResWorld() ? "menus only (2x, world at 1x)" : "full (2x)");
        return retina ? flags : flags & ~HIGH_PIXEL_DENSITY;
    }

    @Inject(method = "queryFramebufferSize", at = @At("RETURN"), cancellable = true)
    private void sun$clamp(CallbackInfoReturnable<Window.FramebufferSize> cir) {
        if (!RetinaSwitch.hiDpiWindow || !RetinaSwitch.oneX()) return;
        int[] p = RetinaSwitch.points(handle());
        Window.FramebufferSize s = cir.getReturnValue();
        if (p[0] > 0 && p[1] > 0) cir.setReturnValue(new Window.FramebufferSize(Math.min(s.width(), p[0]), Math.min(s.height(), p[1])));
    }

    @ModifyVariable(method = "onFramebufferResize", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int sun$clampW(int width) {
        if (!RetinaSwitch.hiDpiWindow || !RetinaSwitch.oneX()) return width;
        int p = RetinaSwitch.points(handle())[0];
        return p > 0 ? Math.min(width, p) : width;
    }

    @ModifyVariable(method = "onFramebufferResize", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int sun$clampH(int height) {
        if (!RetinaSwitch.hiDpiWindow || !RetinaSwitch.oneX()) return height;
        int p = RetinaSwitch.points(handle())[1];
        return p > 0 ? Math.min(height, p) : height;
    }

    /**
     * macOS: fullscreen always uses the screen's current resolution. A "Fullscreen Resolution" from the video
     * settings would switch the whole Mac's display mode while the game runs (other apps and the desktop too).
     */
    @org.spongepowered.asm.mixin.injection.Redirect(method = "*", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Monitor;getPreferredVideoMode(Ljava/util/Optional;)Lcom/mojang/blaze3d/platform/VideoMode;"))
    private com.mojang.blaze3d.platform.VideoMode sun$desktopMode(com.mojang.blaze3d.platform.Monitor monitor, java.util.Optional<com.mojang.blaze3d.platform.VideoMode> wanted) {
        return monitor.getPreferredVideoMode(System.getProperty("os.name", "").startsWith("Mac") ? java.util.Optional.empty() : wanted);
    }

    /**
     * Unattended test (-Dsun.hidden=true): the window is shown fully see-through, behind every other window and never
     * active. A window that is never shown only gets frames taken at a fixed rate on macOS, which hid the real FPS.
     */
    @Inject(method = "show", at = @At("HEAD"), require = 0)
    private void sun$seeThrough(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (Boolean.getBoolean("sun.hidden")) org.lwjgl.sdl.SDLVideo.SDL_SetWindowOpacity(handle(), 0f);
    }

    @Inject(method = "show", at = @At("TAIL"), require = 0)
    private void sun$behind(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!Boolean.getBoolean("sun.hidden") || !RetinaSwitch.mac()) return;
        try {
            long win = org.lwjgl.sdl.SDLProperties.SDL_GetPointerProperty(org.lwjgl.sdl.SDLVideo.SDL_GetWindowProperties(handle()),
                    org.lwjgl.sdl.SDLVideo.SDL_PROP_WINDOW_COCOA_WINDOW_POINTER, 0L);
            long fn = org.lwjgl.system.macosx.ObjCRuntime.getLibrary().getFunctionAddress("objc_msgSend");
            if (win == 0 || fn == 0) return;
            org.lwjgl.system.JNI.invokePPPV(win, org.lwjgl.system.macosx.ObjCRuntime.sel_getUid("setIgnoresMouseEvents:"), 1L, fn);
            org.lwjgl.system.JNI.invokePPPV(win, org.lwjgl.system.macosx.ObjCRuntime.sel_getUid("orderBack:"), 0L, fn);
        } catch (Throwable t) { com.sunclient.SunClient.LOG.warn("Test window stays in front: {}", t.toString()); }
    }

    @Shadow private boolean fullscreenRequested;

    /** Unattended test: never fullscreen, so it can't take over the screen of whoever is using the computer. */
    @Inject(method = "setMode", at = @At("HEAD"), require = 0)
    private void sun$testWindowed(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (Boolean.getBoolean("sun.hidden")) fullscreenRequested = false;
    }
}
