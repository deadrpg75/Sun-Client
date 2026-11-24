package com.vortexclient.mixin;

import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Screens that draw the dirt background directly (resource packs, "working…" screens) get the theme
 * backdrop too. Optional: if another mod loaded GuiScreen first this is skipped, and the per-screen
 * fallbacks (MixinGuiScreenResourcePacks, ClientEvents) still cover the common cases.
 */
@Mixin(GuiScreen.class)
public abstract class MixinGuiScreenBackground extends Gui {
    @Shadow public int width;
    @Shadow public int height;

    @Inject(method = "drawBackground", at = @At("HEAD"), cancellable = true)
    private void vortex$backdrop(int tint, CallbackInfo ci) {
        ci.cancel();
        Theme.backdrop(width, height);
    }
}
