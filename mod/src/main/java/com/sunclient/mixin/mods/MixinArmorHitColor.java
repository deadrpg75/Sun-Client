package com.sunclient.mixin.mods;

import com.sunclient.module.mods.HitColor;
import net.minecraft.client.renderer.entity.layers.LayerArmorBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sunburn "Tint armour too": the armour layer gets the hit tint (it combines textures with the body). */
@Mixin(LayerArmorBase.class)
public abstract class MixinArmorHitColor {
    @Inject(method = "shouldCombineTextures", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$tintArmor(CallbackInfoReturnable<Boolean> cir) {
        if (HitColor.on() && HitColor.INSTANCE.armor.on()
                || com.sunclient.module.mods.OldVisuals.on() && com.sunclient.module.mods.OldVisuals.INSTANCE.armourRed.get()) cir.setReturnValue(true);
    }
}
