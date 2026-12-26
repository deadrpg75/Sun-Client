package com.sunclient.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.module.mods.SkinLayers3D;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3D Skins: the arm you see in first person, drawn with your skin's voxel sleeve. */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Inject(method = "renderHand", at = @At("HEAD"), require = 0)
    private void sunclient$arm(PoseStack poseStack, SubmitNodeCollector collector, int light, ResourceLocation texture, ModelPart arm, boolean sleeve, CallbackInfo ci) {
        PlayerModel model = ((AvatarRenderer<?>) (Object) this).getModel();
        SkinLayers3D.assignArms(model, texture, ((PlayerModelAccess) model).sunclient$slim());
    }
}
