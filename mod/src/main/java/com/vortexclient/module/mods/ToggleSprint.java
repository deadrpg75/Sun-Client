package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.TextHud;
import com.vortexclient.module.setting.BoolSetting;
import net.minecraft.client.settings.KeyBinding;
import org.lwjgl.input.Keyboard;

import java.util.Collections;
import java.util.List;

/** Tap sprint (and optionally sneak) to toggle it. Shows a small status label. */
public class ToggleSprint extends TextHud {
    private final BoolSetting toggleSneak = add(new BoolSetting("Toggle sneak too", false));
    private final BoolSetting showStatus = add(new BoolSetting("Show status", true));
    private boolean sprinting, sneaking;

    public ToggleSprint() {
        super("Toggle Sprint", "Tap your sprint key to keep sprinting", Category.MODS, true, 0.005f, 0.94f);
        background.set(false);
    }

    @Override
    public void onTick() {
        if (mc.thePlayer == null) return;
        KeyBinding sprint = mc.gameSettings.keyBindSprint;
        if (sprint.isPressed()) {
            sprinting = !sprinting;
            if (!sprinting) release(sprint);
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
        if (editing && !sprinting && !sneaking) return Collections.singletonList("Sprinting (Toggled)");
        if (sneaking) return Collections.singletonList("Sneaking (Toggled)");
        if (sprinting) return Collections.singletonList("Sprinting (Toggled)");
        return Collections.emptyList();
    }
}
