package com.vortexclient.mixin.mods;

import com.vortexclient.emote.Emotes;
import net.minecraft.client.model.ModelBiped;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Emotes: after vanilla poses a biped, your own model gets the emote's pose (ModelPlayer then copies it to the outer layer). */
@Mixin(ModelBiped.class)
public abstract class MixinModelBipedEmote {
    @Inject(method = "setRotationAngles", at = @At("TAIL"), require = 0)
    private void vortex$emote(float limbSwing, float limbSwingAmount, float age, float yaw, float pitch, float scale, Entity entity, CallbackInfo ci) {
        Emotes.pose((ModelBiped) (Object) this, entity);
    }
}
