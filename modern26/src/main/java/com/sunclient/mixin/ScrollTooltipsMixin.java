package com.sunclient.mixin;

import com.sunclient.module.Modules;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.joml.Vector2ic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Scrollable Tooltips: moves the tooltip by the scrolled amount. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class ScrollTooltipsMixin {
    @Redirect(method = "tooltip", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;positionTooltip(IIIIII)Lorg/joml/Vector2ic;"), require = 0)
    private Vector2ic sun$scroll(ClientTooltipPositioner p, int sw, int sh, int x, int y, int w, int h) {
        return Modules.SCROLL_TOOLTIPS.shift(p.positionTooltip(sw, sh, x, y, w, h));
    }
}
