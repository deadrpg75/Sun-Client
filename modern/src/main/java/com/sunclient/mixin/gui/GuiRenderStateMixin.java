package com.sunclient.mixin.gui;

import com.sunclient.hooks.HudAlpha;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.gui.render.state.GuiItemRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** HUD element opacity (see HudAlpha). */
@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin {
    @ModifyVariable(method = "submitGuiElement", at = @At("HEAD"), argsOnly = true)
    private GuiElementRenderState sun$fade(GuiElementRenderState e) { return HudAlpha.wrap(e); }

    @Inject(method = "submitItem", at = @At("HEAD"))
    private void sun$fadeItem(GuiItemRenderState item, CallbackInfo ci) {
        if (HudAlpha.value < 0.995f) HudAlpha.ITEMS.put(item, HudAlpha.value);
    }
}
