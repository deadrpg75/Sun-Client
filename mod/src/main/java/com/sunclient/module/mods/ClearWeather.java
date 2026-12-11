package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;

/**
 * Weather Changer: your own weather, on your screen only (the server's weather and gameplay are unchanged).
 * Clear hides rain, snow and thunder; Rain / Thunder show them at the strength you pick (snow in cold biomes).
 */
public class ClearWeather extends Module {
    private final ModeSetting weather = add(new ModeSetting("Weather", "Clear", "Rain", "Thunder"));
    private final NumberSetting rainStrength = add(new NumberSetting("Rain strength", 100, 10, 100, 5, "%"));
    private final NumberSetting thunderStrength = add(new NumberSetting("Thunder darkness", 100, 0, 100, 5, "%"));
    private final BoolSetting rain = add(new BoolSetting("Hide rain and snow", true));          // kept for old configs (Clear)
    private final BoolSetting thunder = add(new BoolSetting("Hide thunder", true));

    public ClearWeather() {
        super("Weather Changer", "Weather changer: clear skies, rain or thunder, client side only", Category.MODS, false);
        withId("clear_weather");
    }

    @Override
    public void onTick() {
        if (mc.theWorld == null) return;
        float r = rainStrength.getFloat() / 100f, t = thunderStrength.getFloat() / 100f;
        if (weather.is("Clear")) {
            if (rain.on()) mc.theWorld.setRainStrength(0);
            if (thunder.on()) mc.theWorld.setThunderStrength(0);
        } else if (weather.is("Rain")) {
            mc.theWorld.setRainStrength(r);
            mc.theWorld.setThunderStrength(0);
        } else {
            mc.theWorld.setRainStrength(r);
            mc.theWorld.setThunderStrength(r * t);
        }
    }
}
