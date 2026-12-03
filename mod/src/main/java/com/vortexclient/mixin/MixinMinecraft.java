package com.vortexclient.mixin;

import com.vortexclient.module.mods.Performance;
import com.vortexclient.util.MacFullscreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import org.lwjgl.opengl.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MixinMinecraft {
    @Shadow public GameSettings gameSettings;
    @Shadow private void resize(int width, int height) {}
    @Shadow private boolean fullscreen;

    private void vortex$resize(int w, int h) { resize(w, h); }

    @Inject(method = "runGameLoop", at = @At("HEAD"))
    private void vortex$frameStart(CallbackInfo ci) {
        MacFullscreen.frameStart();
        com.vortexclient.util.WinFullscreen.frameStart();
        com.vortexclient.util.MacNative.flushContextUpdate();   // AppKit's deferred surface update, between frames
        // keep the game the size of the drawable it really has (Retina on or off, windowed or fullscreen)
        Minecraft mc = (Minecraft) (Object) this;
        if (!MacFullscreen.inTransition() && Display.isCreated()) {
            int w = Math.max(1, com.vortexclient.util.Retina.px(Display.getWidth()));
            int h = Math.max(1, com.vortexclient.util.Retina.px(Display.getHeight()));
            if (w != mc.displayWidth || h != mc.displayHeight) vortex$resize(w, h);
        }
        // With the off-screen framebuffer off, vanilla never sets the viewport after the window opens; GL
        // keeps the size from before Retina doubled the drawable, so the game drew in the bottom-left quarter.
        if (!net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled()) {
            net.minecraft.client.renderer.GlStateManager.viewport(0, 0, mc.displayWidth, mc.displayHeight);
        }
    }

    /** Skip clearing the window while macOS animates a fullscreen switch (see MacFullscreen). */
    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;clear(I)V"))
    private void vortex$clear(int mask) {
        if (!MacFullscreen.inTransition()) net.minecraft.client.renderer.GlStateManager.clear(mask);
    }

    /**
     * With the off-screen framebuffer turned off (much faster on Retina) everything draws straight to the
     * window, so during a fullscreen switch the whole frame is skipped, not just the clear and final copy.
     */
    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/EntityRenderer;updateCameraAndRender(FJ)V"))
    private void vortex$render(net.minecraft.client.renderer.EntityRenderer r, float pt, long nanos) {
        if (MacFullscreen.inTransition() && !net.minecraft.client.renderer.OpenGlHelper.isFramebufferEnabled()) return;
        r.updateCameraAndRender(pt, nanos);
    }

    /** Skip showing the frame while macOS animates a fullscreen switch (see MacFullscreen). */
    @Redirect(method = "runGameLoop", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/shader/Framebuffer;framebufferRender(II)V"))
    private void vortex$showFrame(net.minecraft.client.shader.Framebuffer fb, int w, int h) {
        if (!MacFullscreen.inTransition()) fb.framebufferRender(w, h);
    }

    /**
     * While macOS animates a fullscreen switch the frame above isn't cleared or copied to the window, but
     * Display.update() still swapped buffers, so the window flashed between stale and half-drawn images for
     * a second or two. During the switch only handle window events (so the new size is still picked up) and
     * let macOS keep showing the last finished frame.
     */
    @Redirect(method = "updateDisplay", at = @At(value = "INVOKE", target = "Lorg/lwjgl/opengl/Display;update()V", remap = false), require = 0)
    private void vortex$present() {
        if (MacFullscreen.inTransition()) Display.processMessages();
        else Display.update();
    }

    /**
     * On macOS, fullscreen (F11, Video Settings, or saved in options.txt) uses the system's own fullscreen
     * instead of LWJGL's, which leaves a frozen black screen on current macOS. LWJGL keeps thinking it is
     * windowed, so Minecraft's normal resize handling picks up the new size.
     */
    /**
     * macOS blends the game window with whatever is behind it using the frame's alpha channel. Vanilla
     * leaves partial alpha wherever it drew translucent things (the scoreboard writes ~12% alpha text with
     * blending off), which made the sidebar and HUD boxes see-through. Force alpha to 1 before the swap.
     */
    @Inject(method = "updateDisplay", at = @At("HEAD"), require = 0)
    private void vortex$opaqueWindow(CallbackInfo ci) {
        if (MacFullscreen.inTransition()) return;   // clearing mid-resize crashed Apple's GL driver
        if (MacFullscreen.isMac()) {                 // only macOS composites the window with its alpha
            net.minecraft.client.renderer.GlStateManager.colorMask(false, false, false, true);
            net.minecraft.client.renderer.GlStateManager.clearColor(0f, 0f, 0f, 1f);
            net.minecraft.client.renderer.GlStateManager.clear(org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT);
            net.minecraft.client.renderer.GlStateManager.colorMask(true, true, true, true);
        }
        com.vortexclient.util.Afterglow.frame();          // recording / shadow rewind: the finished frame
    }

    @Inject(method = "toggleFullscreen", at = @At("HEAD"), cancellable = true)
    private void vortex$macFullscreen(CallbackInfo ci) {
        if (com.vortexclient.util.WinFullscreen.active()) {
            ci.cancel();
            boolean target = !com.vortexclient.util.WinFullscreen.isOn();
            com.vortexclient.util.WinFullscreen.set(target);
            gameSettings.fullScreen = target;
            fullscreen = target;          // Video Settings compares this with the option before toggling
            return;
        }
        if (!MacFullscreen.available()) return;
        ci.cancel();
        // at startup (window not shown yet) follow the saved setting rather than flipping the current state
        boolean target = MacFullscreen.hasWindow() ? !MacFullscreen.isFullscreen() : true;
        MacFullscreen.set(target);
        gameSettings.fullScreen = target;
    }

    /** Cap the frame rate while the window is not focused. */
    @Inject(method = "getLimitFramerate", at = @At("HEAD"), cancellable = true)
    private void vortex$limitUnfocused(CallbackInfoReturnable<Integer> cir) {
        Performance p = Performance.INSTANCE;
        if (p != null && p.isEnabled() && p.unfocusedFps.getInt() > 0 && !Display.isActive()) {
            cir.setReturnValue(p.unfocusedFps.getInt());
            return;
        }
        // vanilla draws menus outside a world at 30 FPS; Sun Client's animated screens need 60
        Minecraft mc = (Minecraft) (Object) this;
        if (mc.theWorld == null && mc.currentScreen != null) cir.setReturnValue(Math.max(60, Math.min(gameSettings.limitFramerate, 120)));
    }

    /** Skip per-frame glGetError() calls, which force a CPU/GPU sync. */
    @Inject(method = "checkGLError", at = @At("HEAD"), cancellable = true)
    private void vortex$skipGlError(String message, CallbackInfo ci) {
        Performance p = Performance.INSTANCE;
        if (p != null && p.isEnabled() && p.skipGlErrorChecks.on()) ci.cancel();
    }
}
