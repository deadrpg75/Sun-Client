package com.sunclient.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.ui.Preview;
import net.minecraft.client.gui.render.pip.GuiSkinRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.gui.pip.GuiSkinRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the previewed cape on the Locker / Sunmarket player (the GUI skin renderer draws only the body). */
@Mixin(GuiSkinRenderer.class)
public abstract class GuiSkinRendererMixin {
    @Inject(method = "renderToTexture(Lnet/minecraft/client/renderer/state/gui/pip/GuiSkinRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V", at = @At("TAIL"))
    private void sunclient$cape(GuiSkinRenderState state, PoseStack pose, SubmitNodeCollector out, CallbackInfo ci) {
        Preview.drawCape(state.playerModel(), pose, out);
    }
}
