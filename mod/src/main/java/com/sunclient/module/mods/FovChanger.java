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
    public final NumberSetting dynamic = add(new NumberSetting("Sprint / speed FOV change", 100, 0, 100, 5, "%").zeroLabel("Off"));
    public final NumberSetting underwater = add(new NumberSetting("Underwater FOV change", 100, 0, 100, 5, "%").zeroLabel("Off"));

    public FovChanger() { super("FOV Changer", "Your field of view, on its own slider", Category.MODS, false); withId("fov_changer"); }

    /** Replaces the base FOV from the Video settings with this module's value. */
    public float apply(float fovFromGame) {
        if (!isEnabled() || mc.gameSettings == null) return fovFromGame;
        float extra = fovFromGame - mc.gameSettings.fovSetting;          // sprint, speed, bow, water
        boolean water = mc.thePlayer != null && mc.thePlayer.isInsideOfMaterial(net.minecraft.block.material.Material.water);
        extra *= (water ? underwater : dynamic).getFloat() / 100f;
        return fov.getFloat() + extra;
    }
}
