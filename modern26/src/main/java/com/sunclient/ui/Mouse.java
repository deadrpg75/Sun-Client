package com.sunclient.ui;

import com.mojang.blaze3d.platform.InputConstants;

/**
 * Mouse buttons in the 1.8.9 / 1.21.11 numbering the shared Sun Client code uses (0 left, 1 right, 2 middle).
 * 26.x reports SDL numbers (1 left, 2 middle, 3 right); without this every left click read as a right click.
 */
public final class Mouse {
    private Mouse() {}

    public static int button(int sdl) {
        switch (sdl) {
            case InputConstants.MOUSE_BUTTON_LEFT: return 0;
            case InputConstants.MOUSE_BUTTON_RIGHT: return 1;
            case InputConstants.MOUSE_BUTTON_MIDDLE: return 2;
            default: return sdl;
        }
    }
}
