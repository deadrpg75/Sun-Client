package com.sunclient.mixin.render;

import com.sunclient.emote.Emotes;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emotes: after Minecraft posed a player (or the armour on them), the emote's pose goes on top. */
@Mixin(HumanoidModel.class)
public abstract class EmotePoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void sun$emote(HumanoidRenderState state, CallbackInfo ci) {
        if (state instanceof AvatarRenderState you) Emotes.pose((HumanoidModel<?>) (Object) this, you.id);
    }
}
