package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skybeat: the sky colour (26.4: a vector in the sky render state). */
@Mixin(SkyRenderer.class)
public abstract class SkybeatSkyMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void sun$skybeatSky(ClientLevel level, float partial, Camera camera, SkyRenderState state, CallbackInfo ci) {
        Vector3fc c = state.skyColor;
        if (c == null) return;
        float[] rgb = {c.x(), c.y(), c.z()};
        Modules.SKYBEAT.sky(rgb);
        state.skyColor = new Vector3f(rgb[0], rgb[1], rgb[2]);
    }

    /** Skybeat: the fog colour (the horizon and distant terrain). */
    @Mixin(FogRenderer.class)
    public abstract static class Fog {
        @Inject(method = "computeFogColor", at = @At("TAIL"), require = 0)
        private void sun$skybeatFog(Camera camera, float partial, ClientLevel level, int rd, float dark, Vector4f dest, CallbackInfo ci) {
            float[] rgb = {dest.x, dest.y, dest.z};
            Modules.SKYBEAT.fog(rgb);
            dest.set(rgb[0], rgb[1], rgb[2], dest.w);
        }
    }
}
