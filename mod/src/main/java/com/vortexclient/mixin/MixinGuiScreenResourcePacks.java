package com.vortexclient.mixin;

import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Resource packs screen: theme backdrop instead of dirt (fallback if the GuiScreen mixin couldn't load). */
@Mixin(GuiScreenResourcePacks.class)
public abstract class MixinGuiScreenResourcePacks extends GuiScreen {
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreenResourcePacks;drawBackground(I)V"))
    private void vortex$backdrop(GuiScreenResourcePacks self, int tint) {
        Theme.backdrop(width, height);
    }
}
