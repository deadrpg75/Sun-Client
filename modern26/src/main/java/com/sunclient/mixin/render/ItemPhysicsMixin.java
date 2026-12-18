package com.sunclient.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sunclient.module.Modules;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.client.renderer.entity.state.ItemEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gravity: dropped items lie flat (blocks sit on the ground) instead of floating and spinning. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemPhysicsMixin {
    @Shadow @Final private RandomSource random;

    @Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/ItemEntityRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$flat(ItemEntityRenderState s, PoseStack pose, SubmitNodeCollector out, CameraRenderState cam, CallbackInfo ci) {
        if (s.item.isEmpty()) return;
        if (Modules.ITEMS_2D.on() && !Modules.GRAVITY.on()) {
            AABB b2 = s.item.getModelBoundingBox();
            pose.pushPose();
            float bob = net.minecraft.util.Mth.sin(s.ageInTicks / 10.0F + s.bobOffset) * 0.1F + 0.1F;
            pose.translate(0.0F, bob + (float) -b2.minY + 0.0625F, 0.0F);
            pose.rotate(net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().rotation());
            pose.scale(1.0F, 1.0F, 0.02F);
            ItemEntityRenderer.submitMultipleFromCount(pose, out, s.lightCoords, s, random, b2);
            pose.popPose();
            ci.cancel();
            return;
        }
        if (!Modules.GRAVITY.on()) return;
        AABB box = s.item.getModelBoundingBox();
        pose.pushPose();
        pose.rotate(Axis.YP.rotation(s.bobOffset * 6.2831855F));
        if (box.getZsize() > 0.0625) {
            pose.translate(0.0F, (float) -box.minY, 0.0F);                  // a block: resting on its bottom
        } else {
            pose.translate(0.0F, 0.02F, 0.0F);                               // a flat item: lying down
            pose.rotate(Axis.XP.rotationDegrees(90));
        }
        ItemEntityRenderer.submitMultipleFromCount(pose, out, s.lightCoords, s, random, box);
        pose.popPose();
        ci.cancel();
    }
}
