package com.vortexclient.mixin.mods;

import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.GuiNewChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Chat Tweaks reads and edits the chat's lines (copy / delete / stack). */
@Mixin(GuiNewChat.class)
public interface AccessorGuiNewChat {
    @Accessor("chatLines")
    List<ChatLine> vortex$chatLines();

    @Accessor("drawnChatLines")
    List<ChatLine> vortex$drawnChatLines();

    @Accessor("scrollPos")
    int vortex$scrollPos();

    @Accessor("scrollPos")
    void vortex$setScrollPos(int value);
}
