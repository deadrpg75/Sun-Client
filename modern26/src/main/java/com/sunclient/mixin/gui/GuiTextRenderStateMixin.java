package com.sunclient.mixin.gui;

import com.sunclient.hooks.MenuTheme;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Sunrise: white and grey text in vanilla menus becomes ink, without the shadow, so it reads on the light look. */
@Mixin(GuiTextRenderState.class)
public abstract class GuiTextRenderStateMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private static int sun$color(int color) { return com.sunclient.hooks.HudAlpha.color(MenuTheme.remap(color)); }

    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static boolean sun$shadow(boolean shadow) {
        return shadow && !MenuTheme.inkText();
    }
}
