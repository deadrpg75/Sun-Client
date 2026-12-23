package com.sunclient.mixin.render;

import com.sunclient.rewind.RewindAccess;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(LivingEntity.class)
public abstract class RewindLivingMixin implements RewindAccess.Living {
    @Shadow protected abstract void setLivingEntityFlag(int flag, boolean on);
    @Override public void sun$flag(int flag, boolean on) { setLivingEntityFlag(flag, on); }
}
