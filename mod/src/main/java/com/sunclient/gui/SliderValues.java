package com.sunclient.gui;

import net.minecraft.client.gui.GuiButton;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

/**
 * Finds the 0..1 value of any slider button (vanilla, the sound sliders, OptiFine's and Forge's), so the themed
 * button can draw its own knob. Looked up by field name once per class:
 * {@code sliderValue} (dev names, OptiFine, Forge), {@code field_146134_p} (vanilla options slider at runtime)
 * and {@code field_146156_o} (sound slider).
 */
public final class SliderValues {
    private static final String[] NAMES = {"sliderValue", "field_146134_p", "field_146156_o"};
    private static final Map<Class<?>, Field> CACHE = new HashMap<Class<?>, Field>();
    private static final Field NONE;
    static {
        try { NONE = SliderValues.class.getDeclaredField("NONE"); } catch (NoSuchFieldException e) { throw new RuntimeException(e); }
    }

    private SliderValues() {}

    private static Field field(Class<?> c) {
        Field f = CACHE.get(c);
        if (f != null) return f == NONE ? null : f;
        Field found = null;
        for (Class<?> k = c; k != null && k != GuiButton.class && found == null; k = k.getSuperclass()) {
            for (String n : NAMES) {
                try {
                    Field cand = k.getDeclaredField(n);
                    if (cand.getType() == float.class || cand.getType() == double.class) {
                        cand.setAccessible(true);
                        found = cand;
                        break;
                    }
                } catch (Throwable ignored) {}
            }
        }
        // Legacy Fabric names its fields differently: in Minecraft's sliders the value is the first float that can change
        for (Class<?> k = c; k != null && k != GuiButton.class && found == null; k = k.getSuperclass()) {
            if (!k.getName().startsWith("net.minecraft.")) continue;
            for (Field cand : k.getDeclaredFields()) {
                int mod = cand.getModifiers();
                if (cand.getType() != float.class || java.lang.reflect.Modifier.isFinal(mod) || java.lang.reflect.Modifier.isStatic(mod)) continue;
                try { cand.setAccessible(true); found = cand; } catch (Throwable ignored) {}
                break;
            }
        }
        CACHE.put(c, found == null ? NONE : found);
        return found;
    }

    public static boolean isKnown(GuiButton b) {
        return b.getClass() != GuiButton.class && field(b.getClass()) != null;
    }

    public static float get(GuiButton b) {
        Field f = field(b.getClass());
        if (f == null) return 0f;
        try {
            return f.getType() == double.class ? (float) f.getDouble(b) : f.getFloat(b);
        } catch (Throwable e) {
            return 0f;
        }
    }
}
