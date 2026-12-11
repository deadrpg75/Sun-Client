package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;

/** Hurt Cam: how much the camera shakes when you take damage (0 = none, 100 = vanilla). See MixinEntityRendererMods. */
public class NoHurtCam extends Module {
    public static NoHurtCam INSTANCE;

    public final NumberSetting strength = add(new NumberSetting("Shake strength", 0, 0, 200, 10, "%").zeroLabel("Off"));
    public final NumberSetting length = add(new NumberSetting("Shake length", 100, 25, 100, 25, "%"));
    public final BoolSetting hitDirection = add(new BoolSetting("Tilt away from the hit", true));
    public final BoolSetting deathTilt = add(new BoolSetting("Tilt when you die", true));

    public NoHurtCam() {
        super("Hurt Cam", "Hurt cam: more, less or no camera shake when you get hit", Category.MODS, false);
        withId("no_hurt_cam");
        INSTANCE = this;
    }
}
