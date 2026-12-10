package com.sunclient.mixin.mods;

import com.sunclient.module.mods.FogCustomizer;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Scales the fog end distance after vanilla sets it up. */
@Mixin(net.minecraft.client.renderer.EntityRenderer.class)
public abstract class MixinFogCustomizer {
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void sun$fog(int pass, float partialTicks, CallbackInfo ci) {
        FogCustomizer m = FogCustomizer.INSTANCE;
        if (m == null || !m.isEnabled()) return;
        float end = ((com.sunclient.mixin.access.AccessorEntityRenderer) (Object) this).sun$farPlaneDistance() * m.distance.getFloat() / 100f;
        GL11.glFogf(GL11.GL_FOG_END, end);
    }
}
