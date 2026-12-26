package com.sunclient.mixin.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.module.Modules;
import net.minecraft.client.renderer.SkyRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skybeat's dome (before the sun, moon and stars) and the player card (after them), inside the sky pass. */
@Mixin(SkyRenderer.class)
public abstract class SkybeatDrawMixin {
    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), require = 0)
    private void sun$skybeatDome(PoseStack poseStack, float a, float b, float c, net.minecraft.world.level.MoonPhase phase, float d, float e, CallbackInfo ci) {
        try { Modules.SKYBEAT.drawDome(null, new Matrix4f(RenderSystem.getModelViewStack()).mul(poseStack.last().pose())); }
        catch (RuntimeException | LinkageError x) { Modules.failed(Modules.SKYBEAT, x); }
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("TAIL"), require = 0)
    private void sun$skybeatCard(PoseStack poseStack, float a, float b, float c, net.minecraft.world.level.MoonPhase phase, float d, float e, CallbackInfo ci) {
        try { Modules.SKYBEAT.drawSky(null, new Matrix4f(RenderSystem.getModelViewStack()).mul(poseStack.last().pose())); }
        catch (RuntimeException | LinkageError x) { Modules.failed(Modules.SKYBEAT, x); }
    }

    /** The Rays sky has its own sun. */
    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$noSecondSun(float alpha, PoseStack pose, CallbackInfo ci) { if (Modules.SKYBEAT.ownSun()) ci.cancel(); }
}
