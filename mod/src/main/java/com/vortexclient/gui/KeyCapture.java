package com.vortexclient.gui;

import com.vortexclient.module.setting.KeySetting;
import com.vortexclient.util.UiSound;
import org.lwjgl.input.Keyboard;

/**
 * The "press a key" control for key settings. Click the pill, then press a key or a side / middle mouse button.
 * Esc cancels, Backspace or Delete clears the key. Every Solar screen routes input here first while it listens.
 */
public final class KeyCapture {
    private KeyCapture() {}

    private static KeySetting target;

    public static boolean active() {
        if (target != null && !(net.minecraft.client.Minecraft.getMinecraft().currentScreen instanceof VortexScreen)) target = null;
        return target != null;
    }
    public static boolean listening(KeySetting k) { return target == k; }
    public static void stop() { target = null; }

    /** A key went down while listening. */
    public static void key(int code) {
        if (target == null) return;
        if (code == Keyboard.KEY_ESCAPE) { target = null; return; }
        if (code == Keyboard.KEY_BACK || code == Keyboard.KEY_DELETE) target.set(Keyboard.KEY_NONE);
        else if (code != Keyboard.KEY_NONE) target.set(code);
        target = null;
        UiSound.click();
    }

    /** A mouse button went down while listening: left / right cancel, the others become the key (1.8.9: button - 100). */
    public static void mouse(int button) {
        if (target == null) return;
        if (button >= 2) { target.set(button - 100); UiSound.click(); }
        target = null;
    }

    /** Starts listening for {@code k} (test hook). */
    public static void listen(KeySetting k) { target = k; }

    public static float width(KeySetting k) {
        String label = listening(k) ? "Press a key..." : k.display();
        return Math.max(56, Text.width(label, 7.5f, Text.SEMIBOLD) + 22);
    }

    /** Draws the pill with its right edge at {@code right}; returns its width. */
    public static float draw(VortexScreen sc, final KeySetting k, float right, float y) {
        boolean on = listening(k);
        float w = width(k), x = right - w;
        boolean over = sc.hit(x, y, w, 15, new Runnable() { public void run() { target = listening(k) ? null : k; } },
                new Runnable() { public void run() { k.reset(); target = null; } });
        float pulse = on ? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 160.0) : 0;
        RenderUtil.roundedRect(x, y, w, 15, 7.5f, on ? Theme.alpha(Theme.ACCENT, 0xD0) : over ? Theme.ACCENT : Theme.LINE);
        RenderUtil.roundedRect(x + 0.8f, y + 0.8f, w - 1.6f, 13.4f, 6.7f, over && !on ? Theme.SURFACE_HI : Theme.SURFACE);
        if (on) RenderUtil.roundedRect(x + 0.8f, y + 0.8f, w - 1.6f, 13.4f, 6.7f, Theme.alpha(Theme.ACCENT, 0x28 + (int) (0x30 * pulse)));
        String label = on ? "Press a key..." : k.display();
        int col = on ? Theme.ACCENT : k.get() == Keyboard.KEY_NONE ? Theme.INK_SOFT : Theme.INK_STRONG;
        Text.centered(label, x + w / 2f, y + (15 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, col);
        return w;
    }
}
