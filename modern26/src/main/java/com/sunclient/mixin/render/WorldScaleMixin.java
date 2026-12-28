package com.sunclient.mixin.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.sunclient.hooks.WorldScale;
import com.sunclient.hooks.WorldTarget;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the world into a smaller picture (WorldScale) and scales it up before the post effects, the HUD and the menus. */
@Mixin(GameRenderer.class)
public abstract class WorldScaleMixin {
    @Shadow @Final @Mutable private RenderTarget mainRenderTarget;
    @Shadow @Final private RenderTarget hud3DTarget;
    @Shadow @Final private GameRenderState gameRenderState;
    @Shadow public abstract void resize(int width, int height);
    @Unique private RenderTarget sun$window;

    @Inject(method = "render()V", at = @At("HEAD"))
    private void sun$small(CallbackInfo ci) {
        if (sun$window != null) { mainRenderTarget = sun$window; sun$window = null; }
        if (!gameRenderState.shouldRenderLevel) return;
        WindowRenderState win = gameRenderState.windowRenderState;
        float s = WorldScale.frame(win.width);
        if (s >= 0.999f || win.width < 64 || win.height < 64) {
            if (hud3DTarget.width != win.width || hud3DTarget.height != win.height) resize(win.width, win.height);
            return;
        }
        if (mainRenderTarget.width != win.width || mainRenderTarget.height != win.height) mainRenderTarget.resize(win.width, win.height);
        int w = Math.round(win.width * s), h = Math.round(win.height * s);
        sun$window = mainRenderTarget;
        WorldTarget.begin();
        mainRenderTarget = WorldTarget.get(w, h);
        win.width = w;
        win.height = h;
        if (hud3DTarget.width != w || hud3DTarget.height != h) resize(w, h);
    }

    @Inject(method = "applyPostEffects", at = @At("HEAD"))
    private void sun$large(CallbackInfo ci) {
        if (sun$window == null) return;
        mainRenderTarget = sun$window;
        sun$window = null;
        gameRenderState.windowRenderState.width = mainRenderTarget.width;
        gameRenderState.windowRenderState.height = mainRenderTarget.height;
        WorldTarget.upscale(mainRenderTarget);
        WorldTarget.late(mainRenderTarget);
    }
}
