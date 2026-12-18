package com.sunclient.mixin;

import com.sunclient.module.Modules;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Titles: resizes the title (drawn 4x) and subtitle (2x), or hides both. */
@Mixin(net.minecraft.client.gui.Hud.class)
public abstract class TitlesMixin {
    @Inject(method = "extractTitle", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$hide(CallbackInfo ci) { if (Modules.TITLES.hidden()) ci.cancel(); }

    @ModifyConstant(method = "extractTitle", constant = @Constant(floatValue = 4.0F), require = 0)
    private float sun$title(float v) { return Modules.TITLES.title(v); }

    @ModifyConstant(method = "extractTitle", constant = @Constant(floatValue = 2.0F), require = 0)
    private float sun$subtitle(float v) { return Modules.TITLES.subtitle(v); }
}
