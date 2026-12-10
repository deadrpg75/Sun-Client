package com.sunclient.mixin.mods;

import com.sunclient.module.mods.ItemCustomizer;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Item Customizer swing speed: only your own swing animation, on your screen. */
@Mixin(EntityLivingBase.class)
public abstract class MixinSwingSpeed {
    @Inject(method = "getArmSwingAnimationEnd", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$speed(CallbackInfoReturnable<Integer> cir) {
        if (!ItemCustomizer.on() || (Object) this != Minecraft.getMinecraft().thePlayer) return;
        cir.setReturnValue(Math.max(1, Math.round(cir.getReturnValue() * 100f / ItemCustomizer.INSTANCE.swing.getFloat())));
    }
}
