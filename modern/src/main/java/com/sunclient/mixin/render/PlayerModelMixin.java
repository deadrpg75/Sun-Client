package com.sunclient.mixin.render;

import com.sunclient.module.mods.SkinLayers3D;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 3D Skins: picks the voxel meshes for the skin this model is about to draw. */
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin {
    @Shadow @Final private boolean slim;

    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;)V", at = @At("TAIL"), require = 0)
    private void sunclient$skinLayers(AvatarRenderState state, CallbackInfo ci) {
        SkinLayers3D.assign((PlayerModel) (Object) this, state, slim);
    }
}
