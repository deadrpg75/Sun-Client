package com.sunclient.mixin.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.sunclient.hooks.WorldScale;
import com.sunclient.hooks.WorldTarget;
import com.sunclient.mixin.MainTargetAccess;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the world into a smaller picture (WorldScale) and scales it up before the outlines, the HUD and the menus. */
@Mixin(value = GameRenderer.class, priority = 900)
public abstract class WorldScaleMixin {
    @Unique private RenderTarget sun$window;

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void sun$small(DeltaTracker delta, boolean level, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (sun$window != null) { ((MainTargetAccess) mc).sun$mainTarget(sun$window); sun$window = null; }
        RenderTarget main = mc.getMainRenderTarget();
        float s = WorldScale.frame(main.width);
        if (s >= 0.999f || main.width < 64 || main.height < 64) return;
        sun$window = main;
        WorldTarget.begin();
        ((MainTargetAccess) mc).sun$mainTarget(WorldTarget.get(Math.round(main.width * s), Math.round(main.height * s)));
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V", shift = At.Shift.AFTER))
    private void sun$large(DeltaTracker delta, boolean level, CallbackInfo ci) {
        if (sun$window == null) return;
        ((MainTargetAccess) Minecraft.getInstance()).sun$mainTarget(sun$window);
        WorldTarget.upscale(sun$window);
        WorldTarget.late(sun$window);
        sun$window = null;
    }
}
