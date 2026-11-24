package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.NumberSetting;

/** Turns down (or off) the camera shake when you take damage. See MixinEntityRendererMods. */
public class NoHurtCam extends Module {
    public static NoHurtCam INSTANCE;
    public final NumberSetting strength = add(new NumberSetting("Shake strength", 0, 0, 100, 10, "%").zeroLabel("Off"));

    public NoHurtCam() {
        super("No Hurt Cam", "Less or no camera shake when you get hit", Category.MODS, false);
        INSTANCE = this;
    }
}
