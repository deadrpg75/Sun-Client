package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.NumberSetting;

/** Turns down (or off) the camera shake when you take damage. See MixinEntityRendererMods. */
public class NoHurtCam extends Module {
    public static NoHurtCam INSTANCE;
    public final NumberSetting strength = add(new NumberSetting("Shake strength", 0, 0, 100, 10, "%").zeroLabel("Off"));

    public NoHurtCam() {
        super("No Hurt Cam", "Less or no camera shake when you get hit", Category.MODS, false);
        INSTANCE = this;
    }
}
