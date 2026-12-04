package com.vortexclient.event;

import net.minecraft.util.IChatComponent;

/** A chat line arrived. type 0 = chat, 1 = system, 2 = action bar. Change {@link #message}, or cancel to hide it. */
public class ClientChatReceivedEvent extends Event {
    public final byte type;
    public IChatComponent message;

    public ClientChatReceivedEvent(byte type, IChatComponent message) { this.type = type; this.message = message; }
}
