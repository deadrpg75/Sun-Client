package com.sunclient.module.setting;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.GameSettings;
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
        binding.setKeyCode(code == null ? Keyboard.KEY_NONE : code);
        KeyBinding.resetKeyBindingArrayAndHash();
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings != null) mc.gameSettings.saveOptions();
    }

    @Override public boolean isDefault() { return binding.getKeyCode() == binding.getKeyCodeDefault(); }

    @Override public void reset() { set(binding.getKeyCodeDefault()); }

    /** "C", "Right Shift", "Button 4", or "None". */
    public String display() { return name(get()); }

    public static String name(int code) {
        if (code == Keyboard.KEY_NONE) return "None";
        if (code == Keyboard.KEY_RSHIFT) return "Right Shift";
        if (code == Keyboard.KEY_LSHIFT) return "Left Shift";
        if (code < 0) return "Mouse " + (code + 101);
        String s = GameSettings.getKeyDisplayString(code);
        return s == null || s.isEmpty() ? "Key " + code : s.length() > 1 ? s.charAt(0) + s.substring(1).toLowerCase() : s;
    }

    @Override public void save(JsonObject o) {}
    @Override public void load(JsonObject o) {}
}
