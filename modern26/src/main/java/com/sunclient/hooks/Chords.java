package com.sunclient.hooks;

import com.mojang.blaze3d.platform.InputConstants;
import com.sunclient.config.ClientSettings;
import com.sunclient.mixin.KeyMappingAccess;
import com.sunclient.ui.Keyboard;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Key bindings made of two keys ("Left Shift + A"): hold the first, press the second. Works for every binding in
 * Controls. Minecraft itself only knows single keys, so a binding with two is unbound for Minecraft (options.txt) and
 * its keys are kept in ClientSettings.chords; giving it a single key again ends the pair.
 */
public final class Chords {
    private Chords() {}

    private static Map<String, InputConstants.Key[]> map;       // binding → {held, main}
    private static String read;
    /** Mouse buttons held while playing (a pair may start with one). */
    private static final Set<InputConstants.Key> mouse = new HashSet<>();

    private static Map<String, InputConstants.Key[]> map() {
        String s = ClientSettings.get().chords;
        if (map != null && s.equals(read)) return map;
        read = s;
        map = new LinkedHashMap<>();
        for (String e : s.split("\\|")) {
            int eq = e.lastIndexOf('='), c = e.lastIndexOf(',');
            if (eq <= 0 || c < eq) continue;
            try { map.put(e.substring(0, eq), new InputConstants.Key[]{InputConstants.getKey(e.substring(eq + 1, c)), InputConstants.getKey(e.substring(c + 1))}); }
            catch (RuntimeException ignored) {}
        }
        return map;
    }

    private static void store() {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, InputConstants.Key[]> e : map.entrySet())
            b.append(b.isEmpty() ? "" : "|").append(e.getKey()).append('=').append(e.getValue()[0].getName()).append(',').append(e.getValue()[1].getName());
        ClientSettings.get().chords = read = b.toString();
        ClientSettings.get().persist();
    }

    /** The binding's two keys {held, main}, or null when it has a single key or none. */
    public static InputConstants.Key[] of(KeyMapping k) {
        return k == null || map().isEmpty() || !((KeyMappingAccess) k).sun$key().equals(InputConstants.UNKNOWN) ? null : map().get(k.getName());
    }

    public static void set(KeyMapping k, InputConstants.Key held, InputConstants.Key main) {
        k.setKey(InputConstants.UNKNOWN);
        map().put(k.getName(), new InputConstants.Key[]{held, main});
        store();
        saved();
    }

    /** One key (or none) for {@code k}. */
    public static void single(KeyMapping k, InputConstants.Key key) {
        drop(k);
        k.setKey(key);
        saved();
    }

    private static void saved() {
        KeyMapping.resetMapping();
        Minecraft mc = Minecraft.getInstance();
        if (mc.options != null) mc.options.save();
    }

    public static void drop(KeyMapping k) { if (map().remove(k.getName()) != null) store(); }

    // ------------------------------------------------------------------ playing

    public static boolean down(InputConstants.Key key) {
        if (key.equals(InputConstants.UNKNOWN)) return false;
        if (testing) return key.equals(testHeld);
        return key.getType() == InputConstants.Type.MOUSE ? mouse.contains(key) : Keyboard.isKeyDown(key.getValue());
    }

    /** Bindings with two keys whose second key is {@code key} while their first is held. */
    private static List<KeyMapping> matching(InputConstants.Key key) {
        if (map().isEmpty()) return List.of();
        List<KeyMapping> out = new ArrayList<>(1);
        for (String n : map().keySet()) {
            KeyMapping k = KeyMappingAccess.sun$all().get(n);
            InputConstants.Key[] c = of(k);
            if (c != null && c[1].equals(key) && down(c[0])) out.add(k);
        }
        return out;
    }

    /** Minecraft counts a press of {@code key}; true = it went to a pair instead. */
    public static boolean pressed(InputConstants.Key key) {
        List<KeyMapping> l = matching(key);
        for (KeyMapping k : l) ((KeyMappingAccess) k).sun$clicks(((KeyMappingAccess) k).sun$clicks() + 1);
        return !l.isEmpty();
    }

    /** A key went down or up; true = the press went to a pair instead. */
    public static boolean state(InputConstants.Key key, boolean on) {
        if (key.getType() == InputConstants.Type.MOUSE) { if (on) mouse.add(key); else mouse.remove(key); }
        if (map().isEmpty()) return false;
        if (on) {
            List<KeyMapping> l = matching(key);
            for (KeyMapping k : l) k.setDown(true);
            return !l.isEmpty();
        }
        for (String n : map().keySet()) {
            KeyMapping k = KeyMappingAccess.sun$all().get(n);
            InputConstants.Key[] c = of(k);
            if (c != null && (c[0].equals(key) || c[1].equals(key)) && k.isDown()) k.setDown(false);
        }
        return false;
    }

    /** "key pressed == binding" checks (inventory, fullscreen, screenshot): null = Minecraft's own answer stands. */
    public static Boolean matches(KeyMapping k, InputConstants.Key pressed) {
        if (map().isEmpty()) return null;
        InputConstants.Key[] c = of(k);
        if (c != null) return c[1].equals(pressed) && down(c[0]);
        return matching(pressed).isEmpty() ? null : Boolean.FALSE;
    }

    // ------------------------------------------------------------------ names

    public static String name(InputConstants.Key[] c) { return c[0].getDisplayName().getString() + " + " + c[1].getDisplayName().getString(); }

    // ------------------------------------------------------------------ choosing keys

    /** Picking: one key let go again = that key; a second one while the first is held = both. */
    public static final class Picker {
        /** The first key, while it is held. */
        public InputConstants.Key first;

        /** A key or mouse button went down. True = finished. */
        public boolean press(KeyMapping k, InputConstants.Key key) {
            if (key.equals(InputConstants.UNKNOWN) || key.equals(first)) return false;
            if (first == null) {
                if (key.getType() == InputConstants.Type.MOUSE || !down(key)) { single(k, key); return true; }
                first = key;
                return false;
            }
            set(k, first, key);
            first = null;
            return true;
        }

        /** Every frame: the first key was let go alone. True = finished. */
        public boolean poll(KeyMapping k) {
            if (first == null || down(first)) return false;
            single(k, first);
            first = null;
            return true;
        }
    }

    /** Minecraft's Controls screen (mixin/gui/KeyBindsScreenMixin): called every tick to notice a key let go. */
    public interface Controls { void sun$poll(); }

    public static void tick(Minecraft mc) { if (mc.gui.screen() instanceof Controls c) c.sun$poll(); }

    private static boolean testing;
    private static InputConstants.Key testHeld;

    private static boolean press(KeyMapping k, InputConstants.Key key) {
        KeyMapping.set(key, true);
        KeyMapping.click(key);
        boolean held = k.isDown(), counted = k.consumeClick();
        KeyMapping.set(key, false);
        while (k.consumeClick()) { }
        return held && counted && !k.isDown();
    }

    /** Hidden test: Left Shift + A on the zoom key, beside walking left on A. Leaves the pair on, for the Controls picture. */
    public static String selfTest() {
        KeyMapping zoom = com.sunclient.SunClient.ZOOM, left = Minecraft.getInstance().options.keyLeft;
        InputConstants.Key a = InputConstants.getKey("key.keyboard.a"), shift = InputConstants.getKey("key.keyboard.left.shift");
        StringBuilder r = new StringBuilder();
        testing = true;
        try {
            Picker p = new Picker();
            testHeld = shift; p.press(zoom, shift); testHeld = null;
            r.append("one key ").append(p.poll(zoom) && of(zoom) == null && !zoom.isUnbound());
            testHeld = shift;
            r.append(", picked ").append(!p.press(zoom, shift) && !p.poll(zoom) && p.press(zoom, a)).append(" (").append(zoom.getTranslatedKeyMessage().getString()).append(')');
            map = null;                                      // read back from the settings
            r.append(", kept ").append(of(zoom) != null).append(", both keys ").append(press(zoom, a)).append(", A alone left out ").append(!press(left, a));
            r.append(", check ").append(Boolean.TRUE.equals(matches(zoom, a)) && Boolean.FALSE.equals(matches(left, a)));
            testHeld = null;
            r.append(", without Shift: A walks ").append(press(left, a)).append(", zoom rests ").append(!press(zoom, a));
        } finally { testing = false; }
        return r.toString();
    }
}
