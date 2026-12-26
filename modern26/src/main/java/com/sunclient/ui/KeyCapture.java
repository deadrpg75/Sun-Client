package com.sunclient.ui;

import com.mojang.blaze3d.platform.InputConstants;
import com.sunclient.hooks.Chords;
import com.sunclient.module.Setting;
import net.minecraft.client.Minecraft;

/** "Press a key" for key settings: the pill in a mod's options and in Solar Settings → Keybinds. */
public final class KeyCapture {
    private KeyCapture() {}

    private static Setting.Key target;

    /** True while a pill waits for a key (and its screen is still open). */
    public static boolean active() {
        if (target != null && !(Minecraft.getInstance().gui.screen() instanceof SunScreen)) target = null;
        return target != null;
    }

    public static boolean listening(Setting.Key k) { return target == k; }

    public static void stop() { target = null; }

    private static final Chords.Picker picker = new Chords.Picker();

    /** Esc cancels, Backspace / Delete clear, a second key while the first is held makes a pair. */
    public static void key(int code, InputConstants.Key key) {
        if (target == null) return;
        if (picker.first == null) {
            if (code == Keyboard.KEY_ESCAPE) { target = null; return; }
            if (code == Keyboard.KEY_BACK || code == Keyboard.KEY_DELETE) { target.unbind(); done(); return; }
        }
        if (target.mapping() == null) { target = null; return; }
        if (picker.press(target.mapping(), key)) done();
    }

    private static void done() { target = null; UiSound.click(); }

    /** {@code button} = 0 left, 1 right, 2 middle...; {@code raw} = the event's own number. Extra buttons bind; left / right only with a key held. */
    public static void mouse(int button, int raw) {
        if (target == null) return;
        if (picker.first == null && button < 2 || target.mapping() == null) { target = null; return; }
        if (picker.press(target.mapping(), InputConstants.Type.MOUSE.getOrCreate(raw))) done();
    }

    /** Starts listening for {@code k} (test hook). */
    public static void listen(Setting.Key k) { target = k; picker.first = null; }

    private static String label(Setting.Key k) {
        return !listening(k) ? k.display() : picker.first == null ? "Press 1 or 2 keys..." : picker.first.getDisplayName().getString() + " + ...";
    }

    public static float width(Setting.Key k) {
        String label = label(k);
        return Math.max(56, Text.width(label, 7.5f, Text.SEMIBOLD) + 22);
    }

    /** Draws the pill with its right edge at {@code right}; left click listens, right click resets. Returns its width. */
    public static float draw(SunScreen sc, final Setting.Key k, float right, float y) {
        if (listening(k) && picker.poll(k.mapping())) done();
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
