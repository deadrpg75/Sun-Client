package com.vortexclient.mixin.mods;

import com.vortexclient.module.mods.ChatTweaks;
import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.GuiNewChat;
import net.minecraft.util.IChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Chat Tweaks: remembers which message each wrapped chat line belongs to, and the longer chat history. */
@Mixin(GuiNewChat.class)
public abstract class MixinGuiNewChat {
    @Shadow private List<ChatLine> drawnChatLines;

    @Inject(method = "setChatLine", at = @At("RETURN"))
    private void vortex$lineAdded(IChatComponent message, int chatLineId, int updateCounter, boolean displayOnly, CallbackInfo ci) {
        ChatTweaks.linesAdded(drawnChatLines, message, updateCounter);
    }

    @ModifyConstant(method = "setChatLine", constant = @Constant(intValue = 100))
    private int vortex$history(int vanilla) {
        return ChatTweaks.historyLength(vanilla);
    }
}
