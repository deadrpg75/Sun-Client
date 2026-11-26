package com.vortexclient.mixin.mods;

import com.vortexclient.emote.Emotes;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The emote camera: while an emote plays, orientCamera places the camera from the orbit angles (your own facing
 * stays locked) at the gliding distance. Your rotation is swapped in for this one call and put back right after.
 */
@Mixin(net.minecraft.client.renderer.EntityRenderer.class)
public abstract class MixinEmoteCamera {
    @Shadow private float thirdPersonDistance;
    @Shadow private float thirdPersonDistanceTemp;
    private float vortex$yaw, vortex$pitch, vortex$pyaw, vortex$ppitch;
    private boolean vortex$swapped;

    @Inject(method = "orientCamera", at = @At("HEAD"), require = 0)
    private void vortex$emoteCamHead(float pt, CallbackInfo ci) {
        Emotes.frame();
        Entity e = Minecraft.getMinecraft().getRenderViewEntity();
        if (!Emotes.active() || !Emotes.isYou(e)) return;
        vortex$yaw = e.rotationYaw; vortex$pitch = e.rotationPitch;
        vortex$pyaw = e.prevRotationYaw; vortex$ppitch = e.prevRotationPitch;
        e.rotationYaw = e.prevRotationYaw = Emotes.camYaw();
        e.rotationPitch = e.prevRotationPitch = Emotes.camPitch();
        thirdPersonDistance = thirdPersonDistanceTemp = Emotes.distance();
        vortex$swapped = true;
    }

    @Inject(method = "orientCamera", at = @At("RETURN"), require = 0)
    private void vortex$emoteCamTail(float pt, CallbackInfo ci) {
        if (!vortex$swapped) return;
        vortex$swapped = false;
        Entity e = Minecraft.getMinecraft().getRenderViewEntity();
        if (e == null) return;
        e.rotationYaw = vortex$yaw; e.rotationPitch = vortex$pitch;
        e.prevRotationYaw = vortex$pyaw; e.prevRotationPitch = vortex$ppitch;
        thirdPersonDistance = thirdPersonDistanceTemp = 4f;
    }
}
