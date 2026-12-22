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
    @ModifyArg(method = "submitBlockOutline", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;submitHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/state/level/BlockOutlineRenderState;IFZ)V", ordinal = 1), index = 4)
    private int sun$color(int color) {
        return Modules.OUTLINE.on() ? Modules.OUTLINE.color.argb() : color;
    }

    @ModifyArg(method = "submitBlockOutline", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;submitHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/state/level/BlockOutlineRenderState;IFZ)V", ordinal = 1), index = 5)
    private float sun$width(float width) {
        return Modules.OUTLINE.on() ? Modules.OUTLINE.width.f() : width;
    }

    @Inject(method = "submitBlockOutline", at = @At("RETURN"))
    private void sun$overlay(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.renderer.SubmitNodeCollector out,
                             net.minecraft.client.renderer.state.level.LevelRenderState state, CallbackInfo ci) {
        net.minecraft.client.renderer.state.level.BlockOutlineRenderState o = state.blockOutlineRenderState;
        if (o == null || !Modules.OUTLINE.overlay()) return;
        net.minecraft.world.phys.Vec3 c = state.cameraRenderState.pos;
        out.submitCustomGeometry(pose, net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads(), (p, vc) ->
                Modules.OUTLINE.draw(p, vc, o.shape(), o.pos().getX() - c.x, o.pos().getY() - c.y, o.pos().getZ() - c.z));
    }
}
