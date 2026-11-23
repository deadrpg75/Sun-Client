package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;

public class Fullbright extends Module {
    private float savedGamma = 1f;

    public Fullbright() { super("Fullbright", "See clearly in the dark", Category.MODS, false); }

    @Override
    protected void onEnable() {
        // If the game closed while fullbright was on, options.txt holds 100; don't restore to that.
        savedGamma = Math.min(mc.gameSettings.gammaSetting, 1f);
        mc.gameSettings.gammaSetting = 100f;
    }

    @Override
    protected void onDisable() {
        mc.gameSettings.gammaSetting = savedGamma;
    }
}
