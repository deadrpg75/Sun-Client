package com.vortexclient.mixin;

import com.vortexclient.module.mods.Performance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.entity.Entity;
import net.minecraft.tileentity.TileEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Skip chests, signs, skulls and banners beyond the configured distance (big win in lobbies). */
@Mixin(TileEntityRendererDispatcher.class)
public abstract class MixinTileEntityRendererDispatcher {

    @Inject(method = "renderTileEntity", at = @At("HEAD"), cancellable = true)
    private void vortex$cullTile(TileEntity tile, float partialTicks, int destroyStage, CallbackInfo ci) {
        Performance p = Performance.INSTANCE;
        if (p == null || !p.isEnabled()) return;
        int distance = p.tileCull.getInt();
        if (distance <= 0) return;
        Entity viewer = Minecraft.getMinecraft().getRenderViewEntity();
        if (viewer == null) return;
        if (tile.getDistanceSq(viewer.posX, viewer.posY, viewer.posZ) > (double) distance * distance) ci.cancel();
    }
}
