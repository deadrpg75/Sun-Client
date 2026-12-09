package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;

/** No rain, snow or thunder on your screen (client side only). */
public class ClearWeather extends Module {
    public ClearWeather() { super("Clear Skies", "Clear weather: hides rain, snow and thunder", Category.MODS, false); withId("clear_weather"); }

    @Override
    public void onTick() {
        if (mc.theWorld == null) return;
        mc.theWorld.setRainStrength(0);
        mc.theWorld.setThunderStrength(0);
    }
}
