package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.ModeSetting;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.IChatComponent;

import java.text.SimpleDateFormat;
import java.util.Date;

/** Puts the time in front of chat messages. */
public class ChatTimestamps extends Module {
    public static ChatTimestamps INSTANCE;
    private final ModeSetting format = add(new ModeSetting("Format", "14:05", "2:05 PM", "14:05:09"));

    public ChatTimestamps() {
        super("Chat Timestamps", "Shows when each chat message arrived", Category.MODS, false);
        INSTANCE = this;
    }

    public IChatComponent stamp(IChatComponent msg) {
        String pattern = format.is("2:05 PM") ? "h:mm a" : format.is("14:05:09") ? "HH:mm:ss" : "HH:mm";
        IChatComponent out = new ChatComponentText(EnumChatFormatting.GRAY + "[" + new SimpleDateFormat(pattern).format(new Date()) + "] " + EnumChatFormatting.RESET);
        out.appendSibling(msg);
        return out;
    }
}
