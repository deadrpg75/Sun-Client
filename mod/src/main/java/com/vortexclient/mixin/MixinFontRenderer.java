package com.vortexclient.mixin;

import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.FontRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Light themes: while a vanilla menu is drawn on the light backdrop, its white and grey text is
 * recoloured to the theme's ink and drawn without the dark shadow. Coloured text is left alone.
 */
@Mixin(FontRenderer.class)
public abstract class MixinFontRenderer {
    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int vortex$color(int color) {
        return Theme.remapActive ? Theme.remapText(color) : color;
    }

    @ModifyVariable(method = "drawString(Ljava/lang/String;FFIZ)I", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private boolean vortex$shadow(boolean shadow) {
        return !Theme.remapActive && shadow;
    }
}
