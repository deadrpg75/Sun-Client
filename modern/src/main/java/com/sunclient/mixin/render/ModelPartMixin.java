package com.sunclient.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sunclient.module.mods.SkinLayers3D;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3D Skins: a player's hat, jacket, sleeves and pants draw their voxel mesh instead of the flat box. */
@Mixin(ModelPart.class)
public abstract class ModelPartMixin {
    @Inject(method = "compile", at = @At("HEAD"), cancellable = true, require = 0)
    private void sunclient$voxels(PoseStack.Pose pose, VertexConsumer out, int light, int overlay, int color, CallbackInfo ci) {
        if (SkinLayers3D.draw((ModelPart) (Object) this, pose, out, light, overlay, color)) ci.cancel();
    }
}
