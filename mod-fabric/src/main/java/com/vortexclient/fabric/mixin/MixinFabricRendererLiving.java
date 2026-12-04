package com.vortexclient.fabric.mixin;

import com.vortexclient.event.EventBus;
import com.vortexclient.event.RenderLivingEvent;
import net.minecraft.client.renderer.entity.RendererLivingEntity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** After a name tag (Forge: RenderLivingEvent.Specials.Post). */
@Mixin(RendererLivingEntity.class)
public abstract class MixinFabricRendererLiving<T extends EntityLivingBase> {
    @Inject(method = "renderName(Lnet/minecraft/entity/EntityLivingBase;DDD)V", at = @At("RETURN"))
    @SuppressWarnings("unchecked")
    private void sun$name(T entity, double x, double y, double z, CallbackInfo ci) {
        EventBus.post(new RenderLivingEvent.Specials.Post<T>(entity, (RendererLivingEntity<T>) (Object) this, x, y, z));
    }
}
