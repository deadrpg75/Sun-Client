package com.vortexclient.mixin.retina;

import com.vortexclient.util.Retina;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.GameSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Retina: the window has twice the pixels, so vanilla's GUI scale steps (Small 1, Normal 2, Large 3) came out
 * tiny and Auto jumped to the maximum (7 on a MacBook). With Retina on, Small/Normal/Large become 2/3/4: Normal
 * then takes the same share of the screen as Normal on a 15" MacBook Air without Retina (the owner's reference),
 * just sharper. Auto is left alone.
 */
@Mixin(ScaledResolution.class)
public abstract class MixinRetinaScaledResolution {
    @Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/settings/GameSettings;guiScale:I"), require = 0)
    private int vortex$guiScale(GameSettings settings) {
        int s = settings.guiScale;
        if (s == 0 || Retina.scale() < 1.5f) return s;
        return s + 1;
    }
}
