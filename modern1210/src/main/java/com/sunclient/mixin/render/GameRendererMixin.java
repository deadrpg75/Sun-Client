package com.sunclient.mixin.render;

import com.sunclient.SunClient;
import com.sunclient.module.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Telescope: zooms by narrowing the field of view. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @org.spongepowered.asm.mixin.Shadow @org.spongepowered.asm.mixin.Final private com.mojang.blaze3d.resource.CrossFrameResourcePool resourcePool;

    /** Cosmetic textures: uploads a slice of the 4K art each frame. */
    @Inject(method = "render", at = @At("HEAD"))
    private void sunclient$cosmeticTextures(net.minecraft.client.DeltaTracker delta, boolean render, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        com.sunclient.util.ShaderBench.frame();
        com.sunclient.cosmetic.HiTex.frame();
        com.sunclient.rewind.ReplayScreen.frame();
    }

    /** Motion Blur, after the world and hand are drawn and before the HUD. */
    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V", shift = At.Shift.AFTER))
    private void sun$motionBlur(net.minecraft.client.DeltaTracker delta, boolean render, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        Modules.MOTION_BLUR.apply(resourcePool);
        net.minecraft.resources.ResourceLocation glass = com.sunclient.ui.Glass.effect();
        if (glass != null) {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            net.minecraft.client.renderer.PostChain chain = mc.getShaderManager().getPostChain(glass, net.minecraft.client.renderer.LevelTargetBundle.MAIN_TARGETS);
            if (chain != null) chain.process(mc.getMainRenderTarget(), resourcePool);
        }
    }

    @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
    private void sun$zoom(Camera camera, float partial, boolean useFovSetting, CallbackInfoReturnable<Float> cir) {
        if (!useFovSetting || SunClient.ZOOM == null) return;
        if (Modules.FOV_CHANGER.on()) {
            float base = net.minecraft.client.Minecraft.getInstance().options.fov().get();
            cir.setReturnValue(Modules.FOV_CHANGER.apply(cir.getReturnValue(), base));
        }
        boolean down = SunClient.ZOOM.isDown();
        if (Modules.ZOOM.toggle.on()) down = com.sunclient.util.ZoomToggle.state(down);
        double k = Modules.ZOOM.fovMultiplier(down);
        if (k != 1.0) cir.setReturnValue((float) (cir.getReturnValue() * k));
    }
}
