package com.vortexclient.event;

/** One LWJGL mouse event while playing (no screen open); cancel to hide it from Minecraft. */
public class MouseEvent extends Event {
    public final int x, y, dx, dy, dwheel, button;
    public final boolean buttonstate;
    public final long nanoseconds;

    public MouseEvent() {
        x = org.lwjgl.input.Mouse.getEventX();
        y = org.lwjgl.input.Mouse.getEventY();
        dx = org.lwjgl.input.Mouse.getEventDX();
        dy = org.lwjgl.input.Mouse.getEventDY();
        dwheel = org.lwjgl.input.Mouse.getEventDWheel();
        button = org.lwjgl.input.Mouse.getEventButton();
        buttonstate = org.lwjgl.input.Mouse.getEventButtonState();
        nanoseconds = org.lwjgl.input.Mouse.getEventNanoseconds();
    }
}
