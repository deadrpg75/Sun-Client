package com.sunclient.mixin.render;

import com.sunclient.module.Modules;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Highlight: colour and thickness of the block outline (the normal one, not the high-contrast backing). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @ModifyArg(method = "renderBlockOutline", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;DDDLnet/minecraft/client/renderer/state/BlockOutlineRenderState;IF)V", ordinal = 1), index = 6)
    private int sun$color(int color) {
        return Modules.OUTLINE.on() ? Modules.OUTLINE.color.argb() : color;
    }

    @ModifyArg(method = "renderBlockOutline", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;DDDLnet/minecraft/client/renderer/state/BlockOutlineRenderState;IF)V", ordinal = 1), index = 7)
    private float sun$width(float width) {
        return Modules.OUTLINE.on() ? Modules.OUTLINE.width.f() : width;
    }

    /** After the lines: asking for another buffer ends the one they are written to. */
    @Inject(method = "renderBlockOutline", at = @At("RETURN"))
    private void sun$overlay(net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers, com.mojang.blaze3d.vertex.PoseStack pose, boolean translucent,
                             net.minecraft.client.renderer.state.LevelRenderState state, CallbackInfo ci) {
        net.minecraft.client.renderer.state.BlockOutlineRenderState o = state.blockOutlineRenderState;
        if (o == null || o.isTranslucent() != translucent || !Modules.OUTLINE.overlay()) return;
        net.minecraft.world.phys.Vec3 c = state.cameraRenderState.pos;
        net.minecraft.client.renderer.rendertype.RenderType t = net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads();
        Modules.OUTLINE.draw(pose.last(), buffers.getBuffer(t), o.shape(), o.pos().getX() - c.x, o.pos().getY() - c.y, o.pos().getZ() - c.z);
        buffers.endBatch(t);
    }
}
