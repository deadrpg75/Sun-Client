package com.vortexclient.mixin;

import com.vortexclient.module.mods.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.ICamera;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Entity culling: skip mobs, items, armor stands etc. beyond the configured distance. */
@Mixin(RenderManager.class)
public abstract class MixinRenderManager {

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void vortex$cullDistant(Entity entity, ICamera camera, double camX, double camY, double camZ,
                                    CallbackInfoReturnable<Boolean> cir) {
        Performance p = Performance.INSTANCE;
        if (p == null || !p.isEnabled()) return;
        int distance = p.entityCull.getInt();
        if (distance <= 0) return;
        if (entity == Minecraft.getMinecraft().getRenderViewEntity()) return;
        if (entity instanceof EntityPlayer && !p.cullPlayers.on()) return;
        if (entity.riddenByEntity != null || entity.ridingEntity != null) return;
        if (entity.getDistanceSq(camX, camY, camZ) > (double) distance * distance) cir.setReturnValue(false);
    }
}
