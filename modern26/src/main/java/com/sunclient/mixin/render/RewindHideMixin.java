package com.sunclient.mixin.render;

import com.sunclient.rewind.ReplayScreen;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Rewind replays: only the stand-ins are drawn (paintings and item frames stay). */
@Mixin(EntityRenderDispatcher.class)
public abstract class RewindHideMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true, require = 0)
    private <E extends Entity> void sun$rewindHide(E entity, Frustum frustum, double x, double y, double z, float partialTicks, CallbackInfoReturnable<Boolean> cir) {
        if (ReplayScreen.hides(entity)) cir.setReturnValue(false);
    }
}
