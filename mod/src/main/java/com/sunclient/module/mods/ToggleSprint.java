package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

import java.util.Collections;
import java.util.List;

/** Tap sprint (and optionally sneak) to toggle it. Shows a small status label. */
public class ToggleSprint extends TextHud {
    private final com.sunclient.module.setting.ModeSetting sprintMode = add(new com.sunclient.module.setting.ModeSetting("Sprint", "Toggle", "Always", "Off"));
    private final BoolSetting toggleSneak = add(new BoolSetting("Toggle sneak too", false));
    private final BoolSetting showStatus = add(new BoolSetting("Show status", true));
    private final BoolSetting showHeld = add(new BoolSetting("Show when holding the key", false));
    private final com.sunclient.module.setting.TextSetting sprintText = add(new com.sunclient.module.setting.TextSetting("Sprint text", "Sprinting (Toggled)"));
    private final com.sunclient.module.setting.TextSetting sneakText = add(new com.sunclient.module.setting.TextSetting("Sneak text", "Sneaking (Toggled)"));
    private final com.sunclient.module.setting.TextSetting heldText = add(new com.sunclient.module.setting.TextSetting("Held key text", "Sprinting (Key held)"));
    private boolean sprinting, sneaking;

    public ToggleSprint() {
        super("Toggle Sprint & Sneak", "Tap sprint or sneak to keep it on, or always sprint", Category.MODS, true, 0.005f, 0.94f);
        withId("toggle_sprint");
        background.set(false);
    }

    @Override
    public void onTick() {
        if (mc.thePlayer == null) return;
        KeyBinding sprint = mc.gameSettings.keyBindSprint;
        if (sprintMode.is("Toggle")) {
            if (sprint.isPressed()) {
                sprinting = !sprinting;
                if (!sprinting) release(sprint);
            }
        } else {
            boolean want = sprintMode.is("Always");
            if (sprinting && !want) release(sprint);
            sprinting = want;
        }
        if (sprinting) KeyBinding.setKeyBindState(sprint.getKeyCode(), true);

        KeyBinding sneak = mc.gameSettings.keyBindSneak;
        if (toggleSneak.on()) {
            if (sneak.isPressed()) {
                sneaking = !sneaking;
                if (!sneaking) release(sneak);
            }
            if (sneaking) KeyBinding.setKeyBindState(sneak.getKeyCode(), true);
        } else if (sneaking) {
            sneaking = false;
            release(sneak);
        }
    }

    @Override
    protected void onDisable() {
        if (sprinting) release(mc.gameSettings.keyBindSprint);
        if (sneaking) release(mc.gameSettings.keyBindSneak);
        sprinting = sneaking = false;
    }

    private static void release(KeyBinding kb) {
        int code = kb.getKeyCode();
        KeyBinding.setKeyBindState(code, code > 0 && Keyboard.isKeyDown(code));
    }

    @Override
    protected List<String> lines(boolean editing) {
        if (!showStatus.on() && !editing) return Collections.emptyList();
        if (editing && !sprinting && !sneaking) return Collections.singletonList(sprintText.get());
        if (sneaking) return Collections.singletonList(sneakText.get());
        if (sprinting) return Collections.singletonList(sprintMode.is("Always") ? sprintText.get().replace("Toggled", "Always") : sprintText.get());
        if (showHeld.on() && mc.thePlayer != null && mc.thePlayer.isSprinting()) return Collections.singletonList(heldText.get());
        if (showHeld.on() && mc.thePlayer != null && mc.thePlayer.isSneaking()) return Collections.singletonList(heldText.get().replace("Sprinting", "Sneaking"));
        return Collections.emptyList();
    }
}
