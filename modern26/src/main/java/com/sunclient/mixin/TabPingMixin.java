package com.sunclient.mixin;

import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tab Editor: ping as a number (or hidden) instead of the bars. */
@Mixin(PlayerTabOverlay.class)
public abstract class TabPingMixin {
    @Inject(method = "extractPingIcon", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$ping(GuiGraphicsExtractor g, int width, int x, int y, PlayerInfo info, CallbackInfo ci) {
        if (!Modules.TAB_EDITOR.replaces()) return;
        ci.cancel();
        String t = Modules.TAB_EDITOR.text(info.getLatency());
        if (t == null) return;
        var font = Minecraft.getInstance().font;
        g.text(font, t, x + width - font.width(t) - 1, y, 0xFFFFFFFF, true);
    }
}
