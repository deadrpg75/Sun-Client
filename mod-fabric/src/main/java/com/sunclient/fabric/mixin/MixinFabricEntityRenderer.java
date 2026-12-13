package com.sunclient.fabric.mixin;

import com.sunclient.event.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.EntityRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Screen drawing, fog colour, FOV, the block outline and world-last drawing (Forge: ForgeHooksClient). */
@Mixin(EntityRenderer.class)
/* require = 0: OptiFine rewrites EntityRenderer; with it installed these hooks may not find their target, and a
 * required injection would stop the game at start (OptiFabric). */
public abstract class MixinFabricEntityRenderer {
    @Shadow @Final private Minecraft mc;
    @Shadow private float fogColorRed;
    @Shadow private float fogColorGreen;
    @Shadow private float fogColorBlue;

    @Redirect(require = 0, method = "updateCameraAndRender", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiScreen;drawScreen(IIF)V"))
    private void sun$drawScreen(GuiScreen gui, int mx, int my, float pt) {
        if (!EventBus.post(new GuiScreenEvent.DrawScreenEvent.Pre(gui, mx, my, pt))) gui.drawScreen(mx, my, pt);
        EventBus.post(new GuiScreenEvent.DrawScreenEvent.Post(gui, mx, my, pt));
    }

    @Redirect(require = 0, method = "updateFogColor", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;clearColor(FFFF)V"))
    private void sun$fogColor(float r, float g, float b, float a) {
        EntityViewRenderEvent.FogColors e = new EntityViewRenderEvent.FogColors((EntityRenderer) (Object) this,
                mc.getRenderViewEntity(), null, 0, r, g, b);
        EventBus.post(e);
        fogColorRed = e.red; fogColorGreen = e.green; fogColorBlue = e.blue;
        GlStateManager.clearColor(e.red, e.green, e.blue, a);
    }

    @Inject(require = 0, method = "getFOVModifier", at = @At("RETURN"), cancellable = true)
    private void sun$fov(float pt, boolean useSetting, CallbackInfoReturnable<Float> cir) {
        EntityViewRenderEvent.FOVModifier e = new EntityViewRenderEvent.FOVModifier((EntityRenderer) (Object) this,
                mc.getRenderViewEntity(), null, pt, cir.getReturnValue());
        EventBus.post(e);
        cir.setReturnValue(e.getFOV());
    }

    @Redirect(require = 0, method = "renderWorldPass", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/RenderGlobal;drawSelectionBox(Lnet/minecraft/entity/player/EntityPlayer;Lnet/minecraft/util/MovingObjectPosition;IF)V"))
    private void sun$outline(RenderGlobal rg, EntityPlayer player, MovingObjectPosition target, int sub, float pt) {
        if (!EventBus.post(new DrawBlockHighlightEvent(rg, player, target, sub, player.getHeldItem(), pt))) rg.drawSelectionBox(player, target, sub, pt);
    }

    @Inject(require = 0, method = "renderWorldPass", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/profiler/Profiler;endStartSection(Ljava/lang/String;)V", args = "ldc=hand"))
    private void sun$worldLast(int pass, float pt, long finish, CallbackInfo ci) {
        EventBus.post(new RenderWorldLastEvent(mc.renderGlobal, pt));
    }
}
