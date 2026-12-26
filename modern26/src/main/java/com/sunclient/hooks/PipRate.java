package com.sunclient.hooks;

import com.sunclient.module.Modules;
import net.minecraft.client.Minecraft;

/** Minimap refresh rate (Solar Flare): see PipRateMixin. */
public final class PipRate {
    private PipRate() {}

    /** True = draw last frame's texture again. Only on the HUD (no screen open: inventories show live previews). */
    public static boolean reuse(long now, long drawn) {
        var m = Modules.FPS_BOOST;
        if (m == null || !m.on() || drawn == 0 || Minecraft.getInstance().gui.screen() != null) return false;
        int rate = m.minimapRate.i();
        if (rate >= m.minimapRate.max) return false;              // the top of the slider = every frame
        return now - drawn < 1_000_000_000L / Math.max(1, rate);
    }
}
