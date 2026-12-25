package com.sunclient.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiListExtended;
import net.minecraft.client.gui.GuiSlot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lists decide whether a click is theirs by where the cursor was when they were last drawn: use the click's own spot. */
@Mixin(GuiListExtended.class)
public abstract class MixinListClicks extends GuiSlot {
    private MixinListClicks(Minecraft mc, int w, int h, int top, int bottom, int slot) { super(mc, w, h, top, bottom, slot); }

    @Inject(method = "mouseClicked", at = @At("HEAD"))
    private void sun$here(int x, int y, int button, CallbackInfoReturnable<Boolean> cir) {
        mouseX = x;
        mouseY = y;
    }
}
