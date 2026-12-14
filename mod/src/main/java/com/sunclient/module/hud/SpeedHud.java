package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.ModeSetting;

import java.util.Collections;
import java.util.List;

/** Horizontal speed. */
public class SpeedHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("[speed]");
    private final ModeSetting unit = add(new ModeSetting("Unit", "m/s", "km/h", "mph"));

    public SpeedHud() { super("Speed", "How fast you're moving", false, 0.005f, 0.52f); }

    @Override
    protected List<String> lines(boolean editing) {
        double bps = 0;
        if (mc.thePlayer != null) {
            double dx = mc.thePlayer.posX - mc.thePlayer.prevPosX, dz = mc.thePlayer.posZ - mc.thePlayer.prevPosZ;
            bps = Math.sqrt(dx * dx + dz * dz) * 20;
        }
        if (unit.is("km/h")) return Collections.singletonList(shaped(String.format("%.1f km/h", bps * 3.6), "speed", String.format("%.1f km/h", bps * 3.6)));
        if (unit.is("mph")) return Collections.singletonList(shaped(String.format("%.1f mph", bps * 2.23694), "speed", String.format("%.1f mph", bps * 2.23694)));
        return Collections.singletonList(shaped(String.format("%.2f m/s", bps), "speed", String.format("%.2f m/s", bps)));
    }
}
