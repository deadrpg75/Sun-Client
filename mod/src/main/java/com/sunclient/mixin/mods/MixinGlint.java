package com.sunclient.mixin.mods;

import com.sunclient.module.mods.GlintColorizer;
import com.sunclient.module.mods.ShinyPots;
import net.minecraft.client.renderer.entity.RenderItem;
import net.minecraft.client.resources.model.IBakedModel;
import net.minecraft.item.ItemPotion;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Glint Colorizer + Shiny Pots: the item glint's colour and scroll speed. */
@Mixin(RenderItem.class)
public abstract class MixinGlint {
    private static ItemStack sun$stack;

    @Inject(method = "renderItem(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/resources/model/IBakedModel;)V", at = @At("HEAD"), require = 0)
    private void sun$remember(ItemStack stack, IBakedModel model, CallbackInfo ci) { sun$stack = stack; }

    @ModifyArg(method = "renderEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/RenderItem;renderModel(Lnet/minecraft/client/resources/model/IBakedModel;I)V"), index = 1, require = 0)
    private int sun$colour(int c) {
        ItemStack s = sun$stack;
        if (ShinyPots.on() && s != null && s.getItem() instanceof ItemPotion && !ShinyPots.INSTANCE.colour.is("Normal glint")) {
            int pc = ShinyPots.INSTANCE.colour.is("Custom") ? ShinyPots.INSTANCE.custom.get() : s.getItem().getColorFromItemStack(s, 0);
            return 0xFF000000 | (pc & 0xFFFFFF);
        }
        return GlintColorizer.on() ? GlintColorizer.INSTANCE.argb() : c;
    }

    @ModifyConstant(method = "renderEffect", constant = @Constant(longValue = 3000L), require = 0)
    private long sun$p1(long v) { return (long) GlintColorizer.period(v); }

    @ModifyConstant(method = "renderEffect", constant = @Constant(floatValue = 3000.0F), require = 0)
    private float sun$p1f(float v) { return (long) GlintColorizer.period(v); }

    @ModifyConstant(method = "renderEffect", constant = @Constant(longValue = 4873L), require = 0)
    private long sun$p2(long v) { return (long) GlintColorizer.period(v); }

    @ModifyConstant(method = "renderEffect", constant = @Constant(floatValue = 4873.0F), require = 0)
    private float sun$p2f(float v) { return (long) GlintColorizer.period(v); }
}
