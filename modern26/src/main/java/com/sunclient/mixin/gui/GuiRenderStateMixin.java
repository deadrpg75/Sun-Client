package com.sunclient.mixin.gui;

import com.sunclient.hooks.HudAlpha;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** HUD element opacity (see HudAlpha). */
@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin {
    @ModifyVariable(method = "addGuiElement", at = @At("HEAD"), argsOnly = true)
    private GuiElementRenderState sun$fade(GuiElementRenderState e) { return HudAlpha.wrap(e); }

    @Inject(method = "addItem", at = @At("HEAD"))
    private void sun$fadeItem(GuiItemRenderState item, CallbackInfo ci) {
        if (HudAlpha.value < 0.995f) HudAlpha.ITEMS.put(item, HudAlpha.value);
    }
}
