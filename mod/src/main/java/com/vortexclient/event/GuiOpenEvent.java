package com.vortexclient.event;

import net.minecraft.client.gui.GuiScreen;

/** Before a screen opens (null = closing). Change {@link #gui} to open another one, cancel to keep the current. */
public class GuiOpenEvent extends Event {
    public GuiScreen gui;

    public GuiOpenEvent(GuiScreen gui) { this.gui = gui; }
}
