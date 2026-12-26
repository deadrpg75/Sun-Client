package com.sunclient.util;

import com.sunclient.config.ClientSettings;
import com.sunclient.mixin.access.AccessorKeyBinding;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Key bindings made of two keys ("Left Shift + A"): hold the first, press the second. Works for every binding in
 * Controls. Minecraft itself only knows single keys, so a binding with two is "none" for Minecraft (options.txt) and
 * its keys are kept in ClientSettings.chords; giving it a single key again ends the pair.
 */
public final class Chords {
    private Chords() {}

    /** No key at all: never equal to a pressed key. */
    private static final int NEVER = -99999;

    private static Map<String, int[]> map;       // binding → {held, main}

    private static Map<String, int[]> map() {
        if (map != null) return map;
        map = new LinkedHashMap<String, int[]>();
        String s = ClientSettings.get().chords;
        if (s != null) for (String e : s.split("\\|")) {
            int eq = e.lastIndexOf('='), c = e.lastIndexOf(',');
            if (eq <= 0 || c < eq) continue;
            try { map.put(e.substring(0, eq), new int[]{Integer.parseInt(e.substring(eq + 1, c)), Integer.parseInt(e.substring(c + 1))}); }
            catch (NumberFormatException ignored) {}
        }
        return map;
    }

    private static void store() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, int[]> e : map().entrySet()) b.append(b.length() == 0 ? "" : "|").append(e.getKey()).append('=').append(e.getValue()[0]).append(',').append(e.getValue()[1]);
        ClientSettings.get().chords = b.toString();
        ClientSettings.get().save();
    }

    /** The binding's two keys {held, main}, or null when it has a single key or none. */
    public static int[] of(KeyBinding k) {
        return k == null || k.getKeyCode() != Keyboard.KEY_NONE || map().isEmpty() ? null : map().get(k.getKeyDescription());
    }

    public static void set(KeyBinding k, int held, int main) {
        k.setKeyCode(Keyboard.KEY_NONE);
        map().put(k.getKeyDescription(), new int[]{held, main});
        store();
        saved();
    }

    /** One key (or none) for {@code k}. */
    public static void single(KeyBinding k, int code) {
        if (map().remove(k.getKeyDescription()) != null) store();
        k.setKeyCode(code);
        saved();
    }

    private static void saved() {
        KeyBinding.resetKeyBindingArrayAndHash();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings != null) mc.gameSettings.saveOptions();
    }

    /** Controls' own Reset buttons: the pair is gone, whatever the default key is. */
    public static void drop(KeyBinding k) { if (map().remove(k.getKeyDescription()) != null) store(); }

    // ------------------------------------------------------------------ playing

    public static boolean down(int code) {
        if (code == Keyboard.KEY_NONE) return false;
        if (testing) return code == testHeld;
        if (code < 0) return code + 100 >= 0 && Mouse.isButtonDown(code + 100);
        return code < 256 && Keyboard.isKeyDown(code);
    }

    /** Whether the binding's key, or both of its keys, are held right now. */
    public static boolean down(KeyBinding k) {
        int[] c = of(k);
        return c == null ? down(k.getKeyCode()) : down(c[0]) && down(c[1]);
    }

    /** Bindings with two keys whose second key is {@code code} while their first is held. */
    private static List<KeyBinding> matching(int code) {
        List<KeyBinding> out = new ArrayList<KeyBinding>(1);
        Minecraft mc = Minecraft.getMinecraft();
        if (code == 0 || map().isEmpty() || mc.gameSettings == null) return out;
        for (KeyBinding k : mc.gameSettings.keyBindings) {
            int[] c = of(k);
            if (c != null && c[1] == code && down(c[0])) out.add(k);
        }
        return out;
    }

    /**
     * The key code {@code k} answers to right now, for "key == binding" checks: its second key while the first is
     * held, and nothing while another binding's pair takes the key.
     */
    public static int now(KeyBinding k) {
        int[] c = of(k);
        if (c != null) return down(c[0]) ? c[1] : NEVER;
        int code = k.getKeyCode();
        return code == Keyboard.KEY_NONE || !matching(code).isEmpty() ? NEVER : code;
    }

    /** Minecraft counts a press of {@code code}; true = it went to a pair instead. */
    public static boolean pressed(int code) {
        List<KeyBinding> l = matching(code);
        for (KeyBinding k : l) ((AccessorKeyBinding) k).sun$presses(((AccessorKeyBinding) k).sun$presses() + 1);
        return !l.isEmpty();
    }

    /** A key went down or up; true = the press went to a pair instead. */
    public static boolean state(int code, boolean down) {
        if (code == 0 || map().isEmpty()) return false;
        if (down) {
            List<KeyBinding> l = matching(code);
            for (KeyBinding k : l) ((AccessorKeyBinding) k).sun$pressed(true);
            return !l.isEmpty();
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings != null) for (KeyBinding k : mc.gameSettings.keyBindings) {
            int[] c = of(k);
            if (c != null && (c[0] == code || c[1] == code)) ((AccessorKeyBinding) k).sun$pressed(false);
        }
        return false;
    }

    /** Presses or lets go of a binding (toggle sprint / sneak), whatever keys it has. */
    public static void hold(KeyBinding k, boolean on) {
        if (of(k) == null) KeyBinding.setKeyBindState(k.getKeyCode(), on);
        else ((AccessorKeyBinding) k).sun$pressed(on);
    }

    // ------------------------------------------------------------------ names

    /** "C", "Right Shift", "Mouse 4", "Left Shift + A", or "None". */
    public static String name(KeyBinding k) {
        int[] c = of(k);
        return c == null ? name(k.getKeyCode()) : name(c[0]) + " + " + name(c[1]);
    }

    public static String name(int code) {
        if (code == Keyboard.KEY_NONE) return "None";
        if (code == Keyboard.KEY_RSHIFT) return "Right Shift";
        if (code == Keyboard.KEY_LSHIFT) return "Left Shift";
        if (code == Keyboard.KEY_LCONTROL) return "Left Ctrl";
        if (code == Keyboard.KEY_RCONTROL) return "Right Ctrl";
        if (code == Keyboard.KEY_LMENU) return "Left Alt";
        if (code == Keyboard.KEY_RMENU) return "Right Alt";
        if (code < 0) return "Mouse " + (code + 101);
        String s = GameSettings.getKeyDisplayString(code);
        return s == null || s.isEmpty() ? "Key " + code : s.length() > 1 ? s.charAt(0) + s.substring(1).toLowerCase() : s;
    }

    // ------------------------------------------------------------------ choosing keys

    /** Picking: one key let go again = that key; a second one while the first is held = both. */
    public static final class Picker {
        /** The first key, while it is held. */
        public int first;

        /** A key or mouse button went down. True = finished. */
        public boolean press(KeyBinding k, int code) {
            if (code == Keyboard.KEY_NONE || code == first) return false;
            if (first == 0) {
                if (code < 0) { single(k, code); return true; }
                first = code;
                return false;
            }
            set(k, first, code);
            first = 0;
            return true;
        }

        /** Every frame: the first key was let go alone. True = finished. */
        public boolean poll(KeyBinding k) {
            if (first == 0 || down(first)) return false;
            single(k, first);
            first = 0;
            return true;
        }
    }

    private static boolean testing;
    private static int testHeld;

    private static boolean press(KeyBinding k, int code) {
        KeyBinding.setKeyBindState(code, true);
        KeyBinding.onTick(code);
        boolean held = k.isKeyDown(), counted = k.isPressed();
        KeyBinding.setKeyBindState(code, false);
        while (k.isPressed()) { }
        return held && counted && !k.isKeyDown();
    }

    /** Hidden test (-Dsun.chordtest=true): Left Shift + A on the zoom key, beside walking left on A. */
    public static String selfTest() {
        KeyBinding zoom = com.sunclient.SunClient.ZOOM, left = Minecraft.getMinecraft().gameSettings.keyBindLeft;
        int a = Keyboard.KEY_A, shift = Keyboard.KEY_LSHIFT, before = zoom.getKeyCode();
        StringBuilder r = new StringBuilder();
        testing = true;
        try {
            Picker p = new Picker();
            testHeld = shift;
            r.append("picked ").append(!p.press(zoom, shift) && !p.poll(zoom) && p.press(zoom, a)).append(" (").append(name(zoom)).append(')');
            map = null;                                      // read back from the settings
            r.append(", kept ").append(of(zoom) != null).append(", both keys ").append(press(zoom, a)).append(", A alone left out ").append(!press(left, a));
            r.append(", code ").append(now(zoom) == a && now(left) == NEVER);
            testHeld = 0;
            r.append(", without Shift: A walks ").append(press(left, a)).append(", zoom rests ").append(!press(zoom, a));
            testHeld = shift; p.press(zoom, shift); testHeld = 0;
            r.append(", one key ").append(p.poll(zoom) && zoom.getKeyCode() == shift && of(zoom) == null);
        } finally { testing = false; single(zoom, before); }
        return r.toString();
    }
}
