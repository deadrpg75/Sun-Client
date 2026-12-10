package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.NumberSetting;

/** Fog distance: how far away the fog starts to thicken, as a percentage of the normal view distance. */
public class FogCustomizer extends Module {
    public static FogCustomizer INSTANCE;
    public final NumberSetting distance = add(new NumberSetting("Fog distance", 100, 20, 200, 5, "%"));

    public FogCustomizer() {
        super("Fog Customizer", "Moves the fog closer or further away", Category.MODS, false);
        withId("fog_customizer");
        INSTANCE = this;
    }
}
