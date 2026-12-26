package com.sunclient.mixin.mods;

import com.sunclient.emote.Emotes;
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
    private float sun$yaw, sun$pitch, sun$pyaw, sun$ppitch;
    private boolean sun$swapped, sun$orbited;
    private float sun$seenYaw, sun$seenPitch, sun$seenDistance;

    /** Minecraft picks the chunks to draw again only when you turn, not when just the camera does: ask it to. */
    private static void sun$chunks() {
        net.minecraft.client.renderer.RenderGlobal world = Minecraft.getMinecraft().renderGlobal;
        if (world != null) world.setDisplayListEntitiesDirty();
    }

    @Inject(method = "orientCamera", at = @At("HEAD"), require = 0)
    private void sun$emoteCamHead(float pt, CallbackInfo ci) {
        Emotes.frame();
        Entity e = Minecraft.getMinecraft().getRenderViewEntity();
        if (!Emotes.active() || !Emotes.isYou(e)) {
            if (sun$orbited) { sun$orbited = false; sun$chunks(); }       // back to your own view
            return;
        }
        float yaw = Emotes.camYaw(), pitch = Emotes.camPitch(), distance = Emotes.distance();
        if (!sun$orbited || yaw != sun$seenYaw || pitch != sun$seenPitch || distance != sun$seenDistance) sun$chunks();
        sun$orbited = true;
        sun$seenYaw = yaw; sun$seenPitch = pitch; sun$seenDistance = distance;
        sun$yaw = e.rotationYaw; sun$pitch = e.rotationPitch;
        sun$pyaw = e.prevRotationYaw; sun$ppitch = e.prevRotationPitch;
        e.rotationYaw = e.prevRotationYaw = yaw;
        e.rotationPitch = e.prevRotationPitch = pitch;
        thirdPersonDistance = thirdPersonDistanceTemp = distance;
        sun$swapped = true;
    }

    @Inject(method = "orientCamera", at = @At("RETURN"), require = 0)
    private void sun$emoteCamTail(float pt, CallbackInfo ci) {
        if (!sun$swapped) return;
        sun$swapped = false;
        Entity e = Minecraft.getMinecraft().getRenderViewEntity();
        if (e == null) return;
        e.rotationYaw = sun$yaw; e.rotationPitch = sun$pitch;
        e.prevRotationYaw = sun$pyaw; e.prevRotationPitch = sun$ppitch;
        thirdPersonDistance = thirdPersonDistanceTemp = 4f;
    }
}
