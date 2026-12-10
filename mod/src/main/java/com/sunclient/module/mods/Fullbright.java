package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.NumberSetting;

public class Fullbright extends Module {
    private final NumberSetting brightness = add(new NumberSetting("Brightness", 100, 50, 100, 1, "%"));
    private float savedGamma = 1f;

    public Fullbright() { super("Daylight", "Fullbright: see clearly in the dark", Category.MODS, false); withId("fullbright"); }

    @Override
    protected void onEnable() {
        // If the game closed while fullbright was on, options.txt holds 100; don't restore to that.
        savedGamma = Math.min(mc.gameSettings.gammaSetting, 1f);
        mc.gameSettings.gammaSetting = brightness.getFloat();
    }

    @Override
    public void onTick() {
        if (mc.gameSettings != null) mc.gameSettings.gammaSetting = brightness.getFloat();
    }

    @Override
    protected void onDisable() {
        mc.gameSettings.gammaSetting = savedGamma;
    }
}
