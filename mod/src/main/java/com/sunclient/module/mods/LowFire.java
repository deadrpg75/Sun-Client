package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.NumberSetting;

/** Moves the on-fire overlay down so it covers less of the screen. See MixinItemRendererMods. */
public class LowFire extends Module {
    public static LowFire INSTANCE;
    public final NumberSetting height = add(new NumberSetting("Lower by", 30, 10, 60, 5, "%"));

    public LowFire() {
        super("Low Fire", "Lower fire overlay so you can see when burning", Category.MODS, false);
        INSTANCE = this;
    }
}
