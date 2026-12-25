package com.sunclient.fabric.mixin;

import com.sunclient.gui.RenderUtil;
import com.sunclient.gui.Theme;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.Tessellator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Lists: the theme's panel instead of the dirt texture (Forge has a method of its own for it, see MixinGuiSlot). */
@Mixin(GuiSlot.class)
public abstract class MixinFabricGuiSlot {
    @Shadow public int top;
    @Shadow public int bottom;
    @Shadow public int left;
    @Shadow public int right;

    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/Tessellator;draw()V", ordinal = 0))
    private void sun$noDirt(Tessellator tess) {
        tess.getWorldRenderer().finishDrawing();
        tess.getWorldRenderer().reset();
        RenderUtil.rect(left, top, right - left, bottom - top, Theme.LIGHT ? Theme.alpha(Theme.SURFACE_HI, 0x70) : 0x40000000);
    }
}
