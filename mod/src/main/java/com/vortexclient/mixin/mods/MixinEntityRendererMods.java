package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.NoHurtCam;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No Hurt Cam: vanilla's damage shake, scaled by the module's strength (0 = none). */
@Mixin(net.minecraft.client.renderer.EntityRenderer.class)
public abstract class MixinEntityRendererMods {
    @Inject(method = "hurtCameraEffect", at = @At("HEAD"), cancellable = true)
    private void vortex$hurtCam(float pt, CallbackInfo ci) {
        NoHurtCam m = NoHurtCam.INSTANCE;
        if (m == null || !m.isEnabled()) return;
        ci.cancel();
        float k = m.strength.getFloat() / 100f;
        if (k <= 0 || !(Minecraft.getMinecraft().getRenderViewEntity() instanceof EntityLivingBase)) return;
        EntityLivingBase e = (EntityLivingBase) Minecraft.getMinecraft().getRenderViewEntity();
        float f = e.hurtTime - pt;
        if (e.getHealth() <= 0) GlStateManager.rotate(40f - 8000f / (e.deathTime + pt + 200f), 0, 0, 1);
        if (f < 0) return;
        f /= e.maxHurtTime;
        f = MathHelper.sin(f * f * f * f * (float) Math.PI);
        GlStateManager.rotate(-e.attackedAtYaw, 0, 1, 0);
        GlStateManager.rotate(-f * 14f * k, 0, 0, 1);
        GlStateManager.rotate(e.attackedAtYaw, 0, 1, 0);
    }
}
