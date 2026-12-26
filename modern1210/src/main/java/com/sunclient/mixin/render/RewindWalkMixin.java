package com.sunclient.mixin.render;

import com.sunclient.rewind.RewindAccess;

import net.minecraft.world.entity.WalkAnimationState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(WalkAnimationState.class)
public abstract class RewindWalkMixin implements RewindAccess.Walk {
    @Shadow private float speedOld;
    @Shadow private float speed;
    @Shadow private float position;

    @Override public float sun$position() { return position; }
    @Override public float sun$speed() { return speed; }
    @Override public void sun$set(float p, float s) { position = p; speed = s; speedOld = s; }
}
