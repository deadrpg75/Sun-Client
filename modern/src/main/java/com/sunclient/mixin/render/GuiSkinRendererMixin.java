package com.sunclient.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.sunclient.ui.Preview;
import net.minecraft.client.gui.render.pip.GuiSkinRenderer;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.gui.render.state.pip.GuiSkinRenderState;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Puts the previewed cape on the Locker / Sunmarket player (the GUI skin renderer draws only the body). */
@Mixin(GuiSkinRenderer.class)
public abstract class GuiSkinRendererMixin extends PictureInPictureRenderer<GuiSkinRenderState> {
    protected GuiSkinRendererMixin(MultiBufferSource.BufferSource b) { super(b); }

    @Inject(method = "renderToTexture(Lnet/minecraft/client/gui/render/state/pip/GuiSkinRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch()V"))
    private void sunclient$cape(GuiSkinRenderState state, PoseStack pose, CallbackInfo ci) {
        Preview.drawCape(state.playerModel(), pose, this.bufferSource);
    }
}
