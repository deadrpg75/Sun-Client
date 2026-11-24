package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;

import java.util.Collections;
import java.util.List;

/** Horizontal speed in blocks per second. */
public class SpeedHud extends TextHud {
    public SpeedHud() { super("Speed", "How fast you're moving (blocks/s)", false, 0.005f, 0.52f); }

    @Override
    protected List<String> lines(boolean editing) {
        double bps = 0;
        if (mc.thePlayer != null) {
            double dx = mc.thePlayer.posX - mc.thePlayer.prevPosX, dz = mc.thePlayer.posZ - mc.thePlayer.prevPosZ;
            bps = Math.sqrt(dx * dx + dz * dz) * 20;
        }
        return Collections.singletonList(String.format("%.2f m/s", bps));
    }
}
