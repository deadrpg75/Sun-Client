package com.sunclient.ui;

import org.lwjgl.glfw.GLFW;

/** 1.8.9 key names for the ported screens (GLFW key codes on 1.21.11). */
public final class Keyboard {
    private Keyboard() {}
    public static final int KEY_ESCAPE = GLFW.GLFW_KEY_ESCAPE, KEY_BACK = GLFW.GLFW_KEY_BACKSPACE, KEY_RETURN = GLFW.GLFW_KEY_ENTER,
            KEY_DELETE = GLFW.GLFW_KEY_DELETE, KEY_R = GLFW.GLFW_KEY_R, KEY_M = GLFW.GLFW_KEY_M, KEY_N = GLFW.GLFW_KEY_N, KEY_TAB = GLFW.GLFW_KEY_TAB, KEY_LEFT = GLFW.GLFW_KEY_LEFT,
            KEY_RIGHT = GLFW.GLFW_KEY_RIGHT, KEY_UP = GLFW.GLFW_KEY_UP, KEY_DOWN = GLFW.GLFW_KEY_DOWN, KEY_V = GLFW.GLFW_KEY_V,
            KEY_NUMPADENTER = GLFW.GLFW_KEY_KP_ENTER,
            KEY_Q = GLFW.GLFW_KEY_Q, KEY_E = GLFW.GLFW_KEY_E, KEY_1 = GLFW.GLFW_KEY_1,
            KEY_Z = GLFW.GLFW_KEY_Z, KEY_RSHIFT = GLFW.GLFW_KEY_RIGHT_SHIFT,
            KEY_A = GLFW.GLFW_KEY_A, KEY_D = GLFW.GLFW_KEY_D, KEY_S = GLFW.GLFW_KEY_S, KEY_W = GLFW.GLFW_KEY_W, KEY_SPACE = GLFW.GLFW_KEY_SPACE,
            KEY_LSHIFT = GLFW.GLFW_KEY_LEFT_SHIFT, KEY_LCONTROL = GLFW.GLFW_KEY_LEFT_CONTROL;

    public static boolean isKeyDown(int key) {
        return GLFW.glfwGetKey(net.minecraft.client.Minecraft.getInstance().getWindow().handle(), key) == GLFW.GLFW_PRESS;
    }

    public static boolean ctrl() {
        return isKeyDown(GLFW.GLFW_KEY_LEFT_CONTROL) || isKeyDown(GLFW.GLFW_KEY_RIGHT_CONTROL)
                || isKeyDown(GLFW.GLFW_KEY_LEFT_SUPER) || isKeyDown(GLFW.GLFW_KEY_RIGHT_SUPER);
    }
}
