package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;

/** No rain, snow or thunder on your screen (client side only). */
public class ClearWeather extends Module {
    private final BoolSetting rain = add(new BoolSetting("Hide rain and snow", true));
    private final BoolSetting thunder = add(new BoolSetting("Hide thunder", true));

    public ClearWeather() { super("Clear Skies", "Clear weather: hides rain, snow and thunder", Category.MODS, false); withId("clear_weather"); }

    @Override
    public void onTick() {
        if (mc.theWorld == null) return;
        if (rain.on()) mc.theWorld.setRainStrength(0);
        if (thunder.on()) mc.theWorld.setThunderStrength(0);
    }
}
