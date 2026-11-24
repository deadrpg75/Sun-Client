package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import net.minecraft.util.MathHelper;

import java.util.Collections;
import java.util.List;

/** The way you're facing, e.g. "NE  135°". */
public class DirectionHud extends TextHud {
    private static final String[] DIRS = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};

    public DirectionHud() { super("Direction", "Compass direction you're facing", false, 0.45f, 0.005f); }

    @Override
    protected List<String> lines(boolean editing) {
        float yaw = mc.thePlayer != null ? MathHelper.wrapAngleTo180_float(mc.thePlayer.rotationYaw) : 0;
        float deg = (yaw + 360) % 360;
        String dir = DIRS[Math.round(deg / 45f) & 7];
        return Collections.singletonList(dir + "  " + Math.round(deg) + "°");
    }
}
