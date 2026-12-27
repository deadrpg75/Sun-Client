package com.sunclient.ui;

import com.mojang.blaze3d.platform.InputConstants;

/** 1.8.9 key names for the ported screens (SDL scancodes on 26.x, via Minecraft's InputConstants). */
public final class Keyboard {
    private Keyboard() {}
    public static final int KEY_ESCAPE = InputConstants.KEY_ESCAPE, KEY_BACK = InputConstants.KEY_BACKSPACE, KEY_RETURN = InputConstants.KEY_RETURN,
            KEY_DELETE = InputConstants.KEY_DELETE, KEY_R = InputConstants.KEY_R, KEY_M = InputConstants.KEY_M, KEY_N = InputConstants.KEY_N, KEY_TAB = InputConstants.KEY_TAB, KEY_LEFT = InputConstants.KEY_LEFT,
            KEY_RIGHT = InputConstants.KEY_RIGHT, KEY_UP = InputConstants.KEY_UP, KEY_DOWN = InputConstants.KEY_DOWN, KEY_V = InputConstants.KEY_V,
            KEY_NUMPADENTER = InputConstants.KEY_NUMPADENTER,
            KEY_Q = InputConstants.KEY_Q, KEY_E = InputConstants.KEY_E, KEY_1 = InputConstants.KEY_1,
            KEY_Z = InputConstants.KEY_Z, KEY_RSHIFT = InputConstants.KEY_RSHIFT,
            KEY_A = InputConstants.KEY_A, KEY_D = InputConstants.KEY_D, KEY_S = InputConstants.KEY_S, KEY_W = InputConstants.KEY_W, KEY_SPACE = InputConstants.KEY_SPACE,
            KEY_LSHIFT = InputConstants.KEY_LSHIFT, KEY_LCONTROL = InputConstants.KEY_LCONTROL;

    public static boolean isKeyDown(int key) { return InputConstants.isKeyDown(key); }

    public static boolean ctrl() {
        return isKeyDown(InputConstants.KEY_LCONTROL) || isKeyDown(InputConstants.KEY_RCONTROL)
                || isKeyDown(InputConstants.KEY_LGUI) || isKeyDown(InputConstants.KEY_RGUI);
    }
}
