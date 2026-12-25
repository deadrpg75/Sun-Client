package com.sunclient.mixin;

import com.sunclient.gui.RenderUtil;
import com.sunclient.gui.Theme;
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
    private void sun$overlay(int startY, int endY, int startAlpha, int endAlpha, CallbackInfo ci) {
        ci.cancel();
        if (net.minecraft.client.Minecraft.getMinecraft().theWorld != null) return;      // see-through menus: the rows are clipped instead
        // the Cherry Grove scene of the theme shows through, under a frosted tint, fading softly into the list
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getMinecraft();
        net.minecraft.client.gui.ScaledResolution sr = new net.minecraft.client.gui.ScaledResolution(mc);
        int sw = sr.getScaledWidth(), sh = sr.getScaledHeight();
        RenderUtil.scissor(left, startY, width, endY - startY);
        try { com.sunclient.gui.Scenery.draw(0, 0, sw, sh, 0.55f); } catch (Throwable ignored) {}
        RenderUtil.endScissor();
        boolean header = startY == 0;
        int glass = Theme.LIGHT ? Theme.alpha(0xFFFFFF, 0x8C) : Theme.alpha(Theme.BG_TOP, 0xA8);
        RenderUtil.rect(left, startY, width, endY - startY, glass);
        float fade = 8;
        if (header) RenderUtil.gradient(left, endY, width, fade, Theme.alpha(0x000000, Theme.LIGHT ? 0x18 : 0x40), 0x00000000);
        else RenderUtil.gradient(left, startY - fade, width, fade, 0x00000000, Theme.alpha(0x000000, Theme.LIGHT ? 0x18 : 0x40));
        RenderUtil.rect(left, header ? endY - 0.5f : startY, width, 0.5f, Theme.alpha(0xFFFFFF, Theme.LIGHT ? 0x90 : 0x30));
    }

    @Inject(method = "drawContainerBackground", at = @At("HEAD"), cancellable = true, remap = false)
    private void sun$container(Tessellator tess, CallbackInfo ci) {
        ci.cancel();
        RenderUtil.rect(left, top, right - left, bottom - top, Theme.LIGHT ? Theme.alpha(Theme.SURFACE_HI, 0x70) : 0x40000000);
    }

    @Shadow protected abstract void drawSelectionBox(int x, int y, int mouseX, int mouseY);

    @Redirect(method = "drawScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiSlot;drawSelectionBox(IIII)V"))
    private void sun$clip(GuiSlot self, int x, int y, int mouseX, int mouseY) {
        boolean clip = net.minecraft.client.Minecraft.getMinecraft().theWorld != null;
        if (clip) RenderUtil.scissor(left, top, right - left, bottom - top);
        drawSelectionBox(x, y, mouseX, mouseY);
        if (clip) RenderUtil.endScissor();
    }

    /** Light themes: the black edge shadows and scrollbar track become a soft tint of the theme's ink. */
    @Redirect(method = "drawScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldRenderer;color(IIII)Lnet/minecraft/client/renderer/WorldRenderer;"))
    private WorldRenderer sun$shadows(WorldRenderer wr, int r, int g, int b, int a) {
        if (!Theme.LIGHT || r != 0 || g != 0 || b != 0) return wr.color(r, g, b, a);
        int c = Theme.INK;
        return wr.color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, a / 5);
    }

    /** The selected row: grey outline with black fill → accent outline with a light fill. */
    @Redirect(method = "drawSelectionBox", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/WorldRenderer;color(IIII)Lnet/minecraft/client/renderer/WorldRenderer;"))
    private WorldRenderer sun$selection(WorldRenderer wr, int r, int g, int b, int a) {
        if (!Theme.LIGHT) return wr.color(r, g, b, a);
        int c = (r == 0 && g == 0 && b == 0) ? Theme.SURFACE_HI : Theme.ACCENT;
        return wr.color((c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF, a);
    }
}
