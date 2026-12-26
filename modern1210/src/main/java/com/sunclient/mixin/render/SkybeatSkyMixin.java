package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.SkyRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Skybeat: the sky colour (1.21.11: an RGB int in the sky render state). */
@Mixin(SkyRenderer.class)
public abstract class SkybeatSkyMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
    private void sun$skybeatSky(ClientLevel level, float partial, net.minecraft.world.phys.Vec3 camera, SkyRenderState state, CallbackInfo ci) {
        int c = state.skyColor;
        float[] rgb = {((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
        Modules.SKYBEAT.sky(rgb);
        state.skyColor = (c & 0xFF000000) | (Math.round(rgb[0] * 255) << 16) | (Math.round(rgb[1] * 255) << 8) | Math.round(rgb[2] * 255);
    }

    /** Skybeat: the fog colour (the horizon and distant terrain). */
    @Mixin(FogRenderer.class)
    public abstract static class Fog {
        @Inject(method = "computeFogColor", at = @At("RETURN"), require = 0)
        private void sun$skybeatFog(Camera camera, float partial, ClientLevel level, int rd, float dark, boolean thick, CallbackInfoReturnable<Vector4f> cir) {
            Vector4f v = cir.getReturnValue();
            float[] rgb = {v.x, v.y, v.z};
            Modules.SKYBEAT.fog(rgb);
            v.set(rgb[0], rgb[1], rgb[2], v.w);
        }
    }
}
