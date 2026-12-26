package com.sunclient.gui;

import com.sunclient.module.setting.KeySetting;
import com.sunclient.util.Chords;
import com.sunclient.util.UiSound;
import org.lwjgl.input.Keyboard;

/**
 * The "press a key" control for key settings. Click the pill, then press a key, a side / middle mouse button, or
 * two keys together (hold one, press the other). Esc cancels, Backspace or Delete clears the key. Every Solar screen routes input here first while it listens.
 */
public final class KeyCapture {
    private KeyCapture() {}

    private static KeySetting target;

    public static boolean active() {
        if (target != null && !(net.minecraft.client.Minecraft.getMinecraft().currentScreen instanceof SunScreen)) target = null;
        return target != null;
    }
    public static boolean listening(KeySetting k) { return target == k; }
    public static void stop() { target = null; }

    private static final Chords.Picker picker = new Chords.Picker();
    /** Minecraft's Controls screen is picking and this key is held (0 = none yet). */
    public static int controls;

    /** A key went down while listening: Esc cancels, Backspace / Delete clears, a second key makes a pair. */
    public static void key(int code) {
        if (target == null) return;
        if (picker.first == 0) {
            if (code == Keyboard.KEY_ESCAPE) { target = null; return; }
            if (code == Keyboard.KEY_BACK || code == Keyboard.KEY_DELETE) { target.set(Keyboard.KEY_NONE); done(); return; }
            if (code > 255) { target.set(code); done(); return; }
        }
        if (picker.press(target.binding, code)) done();
    }

    private static void done() { target = null; UiSound.click(); }

    /** A mouse button went down while listening: left / right cancel unless a key is held with them. */
    public static void mouse(int button) {
        if (target == null) return;
        if (picker.first == 0 && button < 2) { target = null; return; }
        if (picker.press(target.binding, button - 100)) done();
    }

    /** Starts listening for {@code k} (test hook). */
    public static void listen(KeySetting k) { target = k; picker.first = 0; }

    private static String label(KeySetting k) {
        return !listening(k) ? k.display() : picker.first == 0 ? "Press 1 or 2 keys..." : Chords.name(picker.first) + " + ...";
    }

    public static float width(KeySetting k) {
        String label = label(k);
        return Math.max(56, Text.width(label, 7.5f, Text.SEMIBOLD) + 22);
    }

    /** Draws the pill with its right edge at {@code right}; returns its width. */
    public static float draw(SunScreen sc, final KeySetting k, float right, float y) {
        if (listening(k) && picker.poll(k.binding)) done();
        boolean on = listening(k);
        float w = width(k), x = right - w;
        boolean over = sc.hit(x, y, w, 15, new Runnable() { public void run() { if (listening(k)) target = null; else listen(k); } },
                new Runnable() { public void run() { k.reset(); target = null; } });
        float pulse = on ? 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 160.0) : 0;
        RenderUtil.roundedRect(x, y, w, 15, 7.5f, on ? Theme.alpha(Theme.ACCENT, 0xD0) : over ? Theme.ACCENT : Theme.LINE);
        RenderUtil.roundedRect(x + 0.8f, y + 0.8f, w - 1.6f, 13.4f, 6.7f, over && !on ? Theme.SURFACE_HI : Theme.SURFACE);
        if (on) RenderUtil.roundedRect(x + 0.8f, y + 0.8f, w - 1.6f, 13.4f, 6.7f, Theme.alpha(Theme.ACCENT, 0x28 + (int) (0x30 * pulse)));
        String label = label(k);
        int col = on ? Theme.ACCENT : k.unbound() ? Theme.INK_SOFT : Theme.INK_STRONG;
        Text.centered(label, x + w / 2f, y + (15 - Text.height(7.5f)) / 2f, 7.5f, Text.SEMIBOLD, col);
        return w;
    }
}
