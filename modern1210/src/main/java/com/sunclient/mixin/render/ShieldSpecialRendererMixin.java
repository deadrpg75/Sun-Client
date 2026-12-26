package com.sunclient.mixin.render;

import com.sunclient.hooks.ShieldTint;
import net.minecraft.client.renderer.special.ShieldSpecialRenderer;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Shield Colours. The holder is only known while the stack is extracted, so the tint rides along in the argument
 * (as a dye colour, which the shield renderer never reads) and becomes the model's tint when it is submitted.
 */
@Mixin(ShieldSpecialRenderer.class)
public abstract class ShieldSpecialRendererMixin {
    private static int sun$tint = -1;

    @Inject(method = "extractArgument(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/core/component/DataComponentMap;", at = @At("RETURN"), cancellable = true, require = 0)
    private void sun$mark(ItemStack stack, CallbackInfoReturnable<DataComponentMap> cir) {
        int t = ShieldTint.tint(stack);
        if (t == -1 || cir.getReturnValue() == null) return;
        cir.setReturnValue(DataComponentMap.builder().addAll(cir.getReturnValue()).set(DataComponents.DYED_COLOR, new DyedItemColor(t & 0xFFFFFF)).build());
    }

    @ModifyVariable(method = "submit", at = @At("HEAD"), argsOnly = true, require = 0)
    private DataComponentMap sun$begin(DataComponentMap map) {
        DyedItemColor c = map != null ? map.get(DataComponents.DYED_COLOR) : null;
        sun$tint = c != null ? (c.rgb() | 0xFF000000) : -1;
        return map;
    }

    @ModifyConstant(method = "submit", constant = @Constant(intValue = -1), require = 0)
    private int sun$color(int vanilla) { return sun$tint; }
}
