package com.sunclient.mixin.mods;

import com.sunclient.util.HudReplay;
import net.minecraft.client.renderer.Tessellator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While a HUD element is recorded (HudReplay), what it draws through the Tessellator is recorded instead. */
@Mixin(Tessellator.class)
public abstract class MixinTessellatorReplay {
    @Inject(method = "draw", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$record(CallbackInfo ci) {
        if (HudReplay.recording != null && HudReplay.tessellator(((Tessellator) (Object) this).getWorldRenderer())) ci.cancel();
    }
}
