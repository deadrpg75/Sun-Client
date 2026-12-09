package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Own Name Tag: your name above you in third person. Pets: drawn next to their owner. */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Inject(method = "shouldShowName(Lnet/minecraft/world/entity/LivingEntity;D)Z", at = @At("RETURN"), cancellable = true)
    private void sun$ownName(LivingEntity entity, double distance, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue() || !Modules.NAMETAG.on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.player && !mc.options.getCameraType().isFirstPerson() && !mc.gui.hud.isHidden() && !entity.isInvisible())
            cir.setReturnValue(true);
    }

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V", at = @At("HEAD"))
    private void sunclient$pet(net.minecraft.client.renderer.entity.state.LivingEntityRenderState state, com.mojang.blaze3d.vertex.PoseStack pose,
                               net.minecraft.client.renderer.SubmitNodeCollector out, net.minecraft.client.renderer.state.level.CameraRenderState camera,
                               org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (!(state instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState a) || a.isInvisible) return;
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        com.sunclient.cosmetic.Pets.renderFor(a.id, a.x, a.y, a.z, pose, com.sunclient.cosmetic.GL.sinkOf(out), a.lightCoords, partial);
    }
}
