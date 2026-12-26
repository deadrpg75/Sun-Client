package com.sunclient.mixin.mods;

import com.sunclient.util.HudReplay;
import net.minecraft.client.gui.GuiNewChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Solar Flare → chat (while it isn't open) is recorded at the HUD refresh rate and on every change, replayed in between. */
@Mixin(GuiNewChat.class)
public abstract class MixinChatReplay {
    @Shadow public abstract void drawChat(int updateCounter);

    private static boolean sun$inside;

    @Inject(method = "drawChat", at = @At("HEAD"), cancellable = true, require = 0)
    private void sun$replay(final int updateCounter, CallbackInfo ci) {
        if (sun$inside || !HudReplay.on()) return;
        ci.cancel();
        sun$inside = true;
        try {
            HudReplay.CHAT.draw(new Runnable() { public void run() { drawChat(updateCounter); } });
        } finally { sun$inside = false; }
    }

    @Inject(method = {"printChatMessageWithOptionalDeletion", "deleteChatLine", "clearChatMessages", "refreshChat", "scroll", "resetScroll"}, at = @At("HEAD"), require = 0)
    private void sun$changed(CallbackInfo ci) { HudReplay.CHAT.invalidate(); }
}
