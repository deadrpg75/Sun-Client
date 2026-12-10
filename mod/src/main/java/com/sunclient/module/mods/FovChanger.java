package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.NumberSetting;

/**
 * Field of view on its own slider. The game still adds its sprint, water and potion FOV changes on top, so only
 * the base value changes. Applied in ClientEvents.onFov.
 */
public class FovChanger extends Module {
    public final NumberSetting fov = add(new NumberSetting("Field of view", 90, 30, 110, 1, "°"));

    public FovChanger() { super("FOV Changer", "Your field of view, on its own slider", Category.MODS, false); withId("fov_changer"); }

    /** Replaces the base FOV from the Video settings with this module's value. */
    public float apply(float fovFromGame) {
        if (!isEnabled() || mc.gameSettings == null) return fovFromGame;
        return fovFromGame - mc.gameSettings.fovSetting + fov.getFloat();
    }
}
