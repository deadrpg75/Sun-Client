package com.sunclient.util;

/** Toggle mode for Telescope: a press switches zoom on, the next press off. */
public final class ZoomToggle {
    private ZoomToggle() {}
    private static boolean on, wasDown;

    public static boolean state(boolean down) {
        if (down && !wasDown) on = !on;
        wasDown = down;
        return on;
    }
}
