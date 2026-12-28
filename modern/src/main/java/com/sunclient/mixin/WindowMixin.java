package com.sunclient.mixin;

import com.mojang.blaze3d.platform.Window;
import com.sunclient.config.ClientSettings;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * macOS Retina off (the max FPS default): the game renders at 1x, a quarter of the pixels. The window hint is set
 * before the window exists (so it's read straight from the config file), and GLFW keeps reporting the 2x backing
 * size on macOS, so the framebuffer size is held to the window size. Sodium Extra's "Reduce resolution on macOS"
 * does the same thing; when it's installed Sun Client leaves the job to it (and keeps its setting in step).
 */
@Mixin(Window.class)
public abstract class WindowMixin implements com.sunclient.hooks.RetinaSwitch.Duck {
    @Shadow private int framebufferWidth;
    @Shadow private int framebufferHeight;
    @Shadow public abstract long handle();

    @Unique private static final boolean MAC = System.getProperty("os.name", "").startsWith("Mac");
    @Unique private static boolean sun$oneX() { return com.sunclient.hooks.RetinaSwitch.oneX(); }

    /** Re-reads the framebuffer size (called by RetinaSwitch when a world loads or unloads). */
    @Shadow private void refreshFramebufferSize() {}

    @Override public void sun$refresh() { refreshFramebufferSize(); }

    /** Retina "Menus only" in a world: the GUI keeps the size it has at 1x, drawn with twice the pixels. */
    @Inject(method = "calculateScale", at = @At("HEAD"), cancellable = true)
    private void sun$scale(int wanted, boolean even, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Integer> cir) {
        if (!com.sunclient.hooks.RetinaSwitch.halfWorld()) return;
        int w = framebufferWidth / 2, h = framebufferHeight / 2, s = 1;
        while (s != wanted && s < w && s < h && w / (s + 1) >= 320 && h / (s + 1) >= 240) s++;
        if (even && s % 2 != 0) s++;
        cir.setReturnValue(s * 2);
    }

    @Shadow private boolean fullscreen;
    @Shadow private boolean actuallyFullscreen;

    @Override public void sun$fullscreen(boolean on) { fullscreen = actuallyFullscreen = on; }

    /** macOS: the window is always made as a normal one and goes fullscreen the Mac's own way (hooks/MacFullscreen). */
    @org.spongepowered.asm.mixin.injection.ModifyArg(method = "<init>", index = 3, at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J"))
    private long sun$noMonitor(long monitor) { return MAC ? 0L : monitor; }

    @Inject(method = "setMode", at = @At("HEAD"), cancellable = true)
    private void sun$noMode(CallbackInfo ci) { if (MAC) ci.cancel(); }

    @Inject(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J"))
    private void sun$retina(CallbackInfo ci) {
        if (Boolean.getBoolean("sun.hidden")) GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);   // unattended test
        com.sunclient.util.HiddenWindow.stayInBackground();
        if (!MAC) return;
        boolean retina = ClientSettings.peekRetina();
        GLFW.glfwWindowHint(GLFW.GLFW_COCOA_RETINA_FRAMEBUFFER, retina ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
        com.sunclient.SunClient.LOG.info("Retina: {}", !retina ? "off (1x, max FPS)" : ClientSettings.peekLowResWorld() ? "menus only (2x, world at 1x)" : "full (2x)");
    }

    @Inject(method = "refreshFramebufferSize", at = @At("TAIL"))
    private void sun$clamp(CallbackInfo ci) {
        if (!sun$oneX()) return;
        int[] w = new int[1], h = new int[1];
        GLFW.glfwGetWindowSize(handle(), w, h);
        if (w[0] > 0 && h[0] > 0) { framebufferWidth = Math.min(framebufferWidth, com.sunclient.hooks.RetinaSwitch.limit(w[0], true)); framebufferHeight = Math.min(framebufferHeight, com.sunclient.hooks.RetinaSwitch.limit(h[0], false)); }
    }

    @ModifyVariable(method = "onFramebufferResize", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int sun$clampW(int width) {
        if (!sun$oneX()) return width;
        int[] w = new int[1], h = new int[1];
        GLFW.glfwGetWindowSize(handle(), w, h);
        return w[0] > 0 ? Math.min(width, com.sunclient.hooks.RetinaSwitch.limit(w[0], true)) : width;
    }

    @ModifyVariable(method = "onFramebufferResize", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int sun$clampH(int height) {
        if (!sun$oneX()) return height;
        int[] w = new int[1], h = new int[1];
        GLFW.glfwGetWindowSize(handle(), w, h);
        return h[0] > 0 ? Math.min(height, com.sunclient.hooks.RetinaSwitch.limit(h[0], false)) : height;
    }

    /** A hidden test can't be closed by a Cmd+Q meant for another app; it ends by itself. */
    @Inject(method = "shouldClose", at = @At("HEAD"), cancellable = true)
    private void sun$ignoreClose(org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (!Boolean.getBoolean("sun.hidden")) return;
        long w = ((com.mojang.blaze3d.platform.Window) (Object) this).handle();
        if (GLFW.glfwWindowShouldClose(w)) {
            com.sunclient.SunClient.LOG.warn("[modsweep] ignored a request to close the window");
            GLFW.glfwSetWindowShouldClose(w, false);
        }
        cir.setReturnValue(false);
    }
}
