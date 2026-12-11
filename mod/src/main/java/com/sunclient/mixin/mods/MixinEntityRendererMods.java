package com.sunclient.mixin.mods;

import com.sunclient.module.mods.NoHurtCam;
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
    private void sun$hurtCam(float pt, CallbackInfo ci) {
        NoHurtCam m = NoHurtCam.INSTANCE;
        if (m == null || !m.isEnabled()) return;
        ci.cancel();
        float k = m.strength.getFloat() / 100f;
        if (!(Minecraft.getMinecraft().getRenderViewEntity() instanceof EntityLivingBase)) return;
        EntityLivingBase e = (EntityLivingBase) Minecraft.getMinecraft().getRenderViewEntity();
        if (e.getHealth() <= 0 && m.deathTilt.on()) GlStateManager.rotate(40f - 8000f / (e.deathTime + pt + 200f), 0, 0, 1);
        if (e.maxHurtTime <= 0) return;
        // Shake length shortens the same curve: at 50% the shake is over in half the time.
        float len = m.length.getFloat() / 100f;
        float f = (e.hurtTime - pt) / e.maxHurtTime;          // 1 → 0 over the hurt time
        f = 1f - (1f - f) / len;
        if (f < 0 || f > 1) return;
        f = MathHelper.sin(f * f * f * f * (float) Math.PI);
        float yaw = m.hitDirection.on() ? e.attackedAtYaw : 0f;
        GlStateManager.rotate(-yaw, 0, 1, 0);
        GlStateManager.rotate(-f * 14f * k, 0, 0, 1);
        GlStateManager.rotate(yaw, 0, 1, 0);
    }
}
