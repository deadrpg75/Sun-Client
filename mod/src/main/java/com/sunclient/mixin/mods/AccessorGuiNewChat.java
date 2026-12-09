package com.sunclient.mixin.mods;

import net.minecraft.client.gui.ChatLine;
import net.minecraft.client.gui.GuiNewChat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** Chat Tweaks reads and edits the chat's lines (copy / delete / stack). */
@Mixin(GuiNewChat.class)
public interface AccessorGuiNewChat {
    @Accessor("chatLines")
    List<ChatLine> sun$chatLines();

    @Accessor("drawnChatLines")
    List<ChatLine> sun$drawnChatLines();

    @Accessor("scrollPos")
    int sun$scrollPos();

    @Accessor("scrollPos")
    void sun$setScrollPos(int value);
}
