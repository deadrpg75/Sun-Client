package com.sunclient.mixin.mods;

import com.sunclient.module.mods.ScrollableTooltips;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Mouse;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Scrollable Tooltips (item tooltips): the wheel moves the tooltip, the size setting scales it around the mouse. */
@Mixin(GuiScreen.class)
public abstract class MixinTooltips {
    private boolean sun$pushed;

    @Inject(method = "renderToolTip", at = @At("HEAD"), require = 0)
    private void sun$begin(net.minecraft.item.ItemStack stack, int x, int y, CallbackInfo ci) {
        sun$pushed = false;
        if (!ScrollableTooltips.on() || stack == null) return;
        ScrollableTooltips t = ScrollableTooltips.INSTANCE;
        int hash = stack.getItem().hashCode() * 31 + stack.getMetadata() + (stack.hasTagCompound() ? stack.getTagCompound().hashCode() : 0);
        if (hash != t.lastHash) { t.lastHash = hash; if (t.reset.get()) { t.scrollX = t.scrollY = 0; } }
        t.lastTooltip = System.currentTimeMillis();
        float s = t.scale.getFloat() / 100f;
        GlStateManager.pushMatrix();
        sun$pushed = true;
        GlStateManager.translate(t.scrollX, t.scrollY, 0);
        if (s != 1f) { GlStateManager.translate(x, y, 0); GlStateManager.scale(s, s, 1); GlStateManager.translate(-x, -y, 0); }
    }

    @Inject(method = "renderToolTip", at = @At("RETURN"), require = 0)
    private void sun$end(net.minecraft.item.ItemStack stack, int x, int y, CallbackInfo ci) {
        if (sun$pushed) GlStateManager.popMatrix();
        sun$pushed = false;
    }

    @Inject(method = "handleMouseInput", at = @At("HEAD"), require = 0)
    private void sun$wheel(CallbackInfo ci) {
        if (ScrollableTooltips.on()) ScrollableTooltips.INSTANCE.wheel(Mouse.getEventDWheel());
    }
}
