package com.sunclient.mixin;

import com.sunclient.module.Modules;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shiny Pots: potions get the enchantment glint. */
@Mixin(ItemStack.class)
public abstract class ShinyPotsMixin {
    @Inject(method = "hasFoil", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$foil(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && Modules.SHINY_POTS.shiny((ItemStack) (Object) this)) cir.setReturnValue(true);
    }
}
