package com.sunclient.mixin.mods;

import com.sunclient.module.mods.ShinyPots;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shiny Pots: every potion (and optionally water bottles) gets the glint. */
@Mixin(ItemPotion.class)
public abstract class MixinShinyPots {
    @Inject(method = "hasEffect", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$shine(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!ShinyPots.on()) return;
        boolean water = stack.getMetadata() == 0;
        if (!water || ShinyPots.INSTANCE.water.get()) cir.setReturnValue(true);
    }
}
