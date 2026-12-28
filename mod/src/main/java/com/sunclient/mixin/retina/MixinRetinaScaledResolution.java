package com.sunclient.mixin.retina;

import com.sunclient.util.Retina;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.settings.GameSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Retina: the window has twice the pixels, so vanilla's GUI scale steps (Small 1, Normal 2, Large 3) came out
 * tiny and Auto jumped to the maximum (7 on a MacBook). With Retina on, Small/Normal/Large become 2/3/4: Normal
 * then takes the same share of the screen as Normal on a 15" MacBook Air without Retina (the owner's reference),
 * just sharper. Auto is left alone.
 * "Menus only" in a world: exactly the GUI size of 1x, with twice the pixels.
 */
@Mixin(ScaledResolution.class)
public abstract class MixinRetinaScaledResolution {
    @Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/settings/GameSettings;guiScale:I"), require = 0)
    private int sun$guiScale(GameSettings settings) {
        int s = settings.guiScale;
        if (s == 0 || Retina.scale() < 1.5f || Retina.halfWorld()) return s;
        return s + 1;
    }

    @Shadow private int scaleFactor;

    @Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;displayWidth:I"), require = 0)
    private int sun$width(Minecraft mc) { return Retina.halfWorld() ? mc.displayWidth / 2 : mc.displayWidth; }

    @Redirect(method = "<init>", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Minecraft;displayHeight:I"), require = 0)
    private int sun$height(Minecraft mc) { return Retina.halfWorld() ? mc.displayHeight / 2 : mc.displayHeight; }

    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void sun$twice(Minecraft mc, CallbackInfo ci) { if (Retina.halfWorld()) scaleFactor *= 2; }
}
