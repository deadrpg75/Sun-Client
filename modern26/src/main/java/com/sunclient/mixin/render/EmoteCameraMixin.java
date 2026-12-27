package com.sunclient.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.sunclient.emote.Emotes;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The emote camera: placed from the orbit angles at the gliding distance; you keep facing where you faced. */
@Mixin(Camera.class)
public abstract class EmoteCameraMixin {
    @ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewYRot(F)F"))
    private float sun$yaw(float yaw) {
        Emotes.frame();
        return Emotes.camera() ? Emotes.camYaw() : yaw;
    }

    @ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getViewXRot(F)F"))
    private float sun$pitch(float pitch) { return Emotes.camera() ? Emotes.camPitch() : pitch; }

    @ModifyArg(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"), index = 0)
    private float sun$distance(float far) { return Emotes.camera() ? far * Emotes.distance() / 4f : far; }
}
