package com.sunclient.module.setting;

import com.google.gson.JsonObject;
import com.sunclient.util.Chords;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

/**
 * A key binding shown in a Solar mod's options. The key lives in Minecraft's own Controls (options.txt), so changing
 * it here or there is the same thing; nothing extra is saved in config/sun.json.
 */
public class KeySetting extends Setting<Integer> {
    public final KeyBinding binding;

    public KeySetting(String name, KeyBinding binding) {
        super(name, binding.getKeyCodeDefault());
        this.binding = binding;
    }

    @Override public Integer get() { return binding.getKeyCode(); }

    @Override
    public void set(Integer code) {
        Chords.single(binding, code == null ? Keyboard.KEY_NONE : code);
    }

    @Override public boolean isDefault() { return Chords.of(binding) == null && binding.getKeyCode() == binding.getKeyCodeDefault(); }

    @Override public void reset() { set(binding.getKeyCodeDefault()); }

    /** "C", "Right Shift", "Mouse 4", "Left Shift + A", or "None". */
    public String display() { return Chords.name(binding); }

    public boolean unbound() { return get() == Keyboard.KEY_NONE && Chords.of(binding) == null; }

    @Override public void save(JsonObject o) {}
    @Override public void load(JsonObject o) {}
}
