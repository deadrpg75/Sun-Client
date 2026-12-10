package com.sunclient.mixin.mods;

import com.sunclient.module.mods.Momentum;
import com.sunclient.module.mods.OldVisuals;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Momentum (camera lean + speed FOV) and 1.7 Visuals' smooth sneak camera. */
@Mixin(EntityRenderer.class)
public abstract class MixinMomentum {
    @Inject(method = "orientCamera", at = @At("HEAD"), require = 0)
    private void sun$lean(float pt, CallbackInfo ci) {
        if (!Momentum.on()) return;
        Momentum.INSTANCE.update(pt);
        float r = Momentum.INSTANCE.roll();
        if (r != 0f) GlStateManager.rotate(r, 0, 0, 1);
    }

    @Inject(method = "getFOVModifier", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$fov(float pt, boolean useSetting, CallbackInfoReturnable<Float> cir) {
        if (Momentum.on() && useSetting) cir.setReturnValue(cir.getReturnValue() + Momentum.INSTANCE.fovAdd());
    }

    @Redirect(method = "orientCamera", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getEyeHeight()F"), require = 0)
    private float sun$eye(Entity e) {
        float want = e.getEyeHeight();
        if (!OldVisuals.on() || !OldVisuals.INSTANCE.oldSneak.get()) { if (OldVisuals.INSTANCE != null) OldVisuals.INSTANCE.eye = -1; return want; }
        OldVisuals o = OldVisuals.INSTANCE;
        if (o.eye < 0 || Math.abs(o.eye - want) > 1) o.eye = want;
        o.eye += (want - o.eye) * 0.25f;
        return o.eye;
    }
}
