package com.vortexclient.mixin;

import com.vortexclient.gui.RenderUtil;
import com.vortexclient.gui.Theme;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** World, server and pack lists: themed header/footer bands, list panel and selection box instead of dirt. */
@Mixin(GuiSlot.class)
public abstract class MixinGuiSlot {
    @Shadow public int width;
    @Shadow public int top;
    @Shadow public int bottom;
    @Shadow public int left;
    @Shadow public int right;

    @Inject(method = "overlayBackground", at = @At("HEAD"), cancellable = true)
    private void vortex$overlay(int startY, int endY, int startAlpha, int endAlpha, CallbackInfo ci) {
        ci.cancel();
        RenderUtil.rect(left, startY, width, endY - startY, Theme.LIGHT ? Theme.SURFACE_LO : Theme.BG_BOTTOM);
        RenderUtil.rect(left, startY == 0 ? endY - 0.5f : startY, width, 0.5f, Theme.LINE);
    }

    @Inject(method = "drawContainerBackground", at = @At("HEAD"), cancellable = true, remap = false)
    private void vortex$container(Tessellator tess, CallbackInfo ci) {
        ci.cancel();
        RenderUtil.rect(left, top, right - left, bottom - top, Theme.LIGHT ? Theme.alpha(Theme.SURFACE_HI, 0x70) : 0x40000000);
    }

    /** Light themes: the black edge shadows and scrollbar track become a soft tint of the theme's ink. */
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldRenderer;color(IIII)Lnet/minecraft/client/renderer/WorldRenderer;"))
    private WorldRenderer vortex$shadows(WorldRenderer wr, int r, int g, int b, int a) {
        if (!Theme.LIGHT || r != 0 || g != 0 || b != 0) return wr.color(r, g, b, a);
        int c = Theme.INK;
        return wr.color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, a / 5);
    }

    /** The selected row: grey outline with black fill → accent outline with a light fill. */
    @Redirect(method = "drawSelectionBox", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldRenderer;color(IIII)Lnet/minecraft/client/renderer/WorldRenderer;"))
    private WorldRenderer vortex$selection(WorldRenderer wr, int r, int g, int b, int a) {
        if (!Theme.LIGHT) return wr.color(r, g, b, a);
        int c = (r == 0 && g == 0 && b == 0) ? Theme.SURFACE_HI : Theme.ACCENT;
        return wr.color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, a);
    }
}
