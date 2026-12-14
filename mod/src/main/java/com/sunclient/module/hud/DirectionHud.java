package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import net.minecraft.util.MathHelper;

import java.util.Collections;
import java.util.List;

/** The way you're facing, e.g. "NE  135°". */
public class DirectionHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("[direction]");
    private static final String[] DIRS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
    private static final String[] NAMES = {"South", "South-West", "West", "North-West", "North", "North-East", "East", "South-East"};
    private final BoolSetting degrees = add(new BoolSetting("Show degrees", true));
    private final BoolSetting fullNames = add(new BoolSetting("Full names", false));
    private final BoolSetting axis = add(new BoolSetting("Show axis (+X / -Z)", false));
    private static final String[] AXES = {"+Z", "+Z -X", "-X", "-X -Z", "-Z", "-Z +X", "+X", "+X +Z"};

    public DirectionHud() { super("Direction", "Compass direction you're facing", false, 0.45f, 0.005f); }

    @Override
    protected List<String> lines(boolean editing) {
        float yaw = mc.thePlayer != null ? MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw) : 0;
        float deg = (yaw + 360) % 360;
        int idx = Math.round(deg / 45f) & 7;
        String dir = fullNames.on() ? NAMES[idx] : DIRS[idx];
        if (axis.on()) dir += " (" + AXES[idx] + ")";
        return Collections.singletonList(shaped(degrees.on() ? dir + "  " + Math.round(deg) + "°" : dir, "direction", dir));
    }
}
