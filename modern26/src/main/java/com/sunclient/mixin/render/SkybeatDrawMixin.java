package com.sunclient.mixin.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.sunclient.module.Modules;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.world.level.MoonPhase;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skybeat's dome (before the sun, moon and stars) and the player card (after them), in the sky's render pass. */
@Mixin(SkyRenderer.class)
public abstract class SkybeatDrawMixin {
    @Inject(method = "prepare", at = @At("HEAD"), require = 0)
    private void sun$skybeatPrepare(net.minecraft.client.renderer.state.level.SkyRenderState state, CallbackInfo ci) {
        try { Modules.SKYBEAT.prepareSky(); }
        catch (RuntimeException | LinkageError x) { Modules.failed(Modules.SKYBEAT, x); }
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("HEAD"), require = 0)
    private void sun$skybeatDome(RenderPass pass, PoseStack poseStack, float sun, float moon, float star, MoonPhase phase, float rain, float stars, CallbackInfo ci) {
        try { Modules.SKYBEAT.drawDome(pass, new Matrix4f(RenderSystem.getModelViewStack()).mul(poseStack.last().pose())); }
        catch (RuntimeException | LinkageError x) { Modules.failed(Modules.SKYBEAT, x); }
    }

    @Inject(method = "renderSunMoonAndStars", at = @At("TAIL"), require = 0)
    private void sun$skybeatCard(RenderPass pass, PoseStack poseStack, float sun, float moon, float star, MoonPhase phase, float rain, float stars, CallbackInfo ci) {
        try { Modules.SKYBEAT.drawSky(pass, new Matrix4f(RenderSystem.getModelViewStack()).mul(poseStack.last().pose())); }
        catch (RuntimeException | LinkageError x) { Modules.failed(Modules.SKYBEAT, x); }
    }

    /** The Rays sky has its own sun. */
    @Inject(method = "renderSun", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$noSecondSun(RenderPass pass, float alpha, PoseStack pose, CallbackInfo ci) { if (Modules.SKYBEAT.ownSun()) ci.cancel(); }
}
