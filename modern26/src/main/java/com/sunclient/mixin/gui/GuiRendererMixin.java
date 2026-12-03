package com.sunclient.mixin.gui;

import com.sunclient.hooks.HudAlpha;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** HUD element opacity for items, which are drawn from an atlas at the end of the frame. */
@Mixin(GuiRenderer.class)
public abstract class GuiRendererMixin {
    @ModifyConstant(method = "submitBlitFromItemAtlas", constant = @Constant(intValue = -1))
    private int sun$fadeItem(int color, GuiItemRenderState item) {
        Float a = HudAlpha.ITEMS.get(item);
        if (a == null) return color;
        int k = Math.round(255 * a);
        return (k << 24) | (k << 16) | (k << 8) | k;       // the atlas is premultiplied
    }
}
