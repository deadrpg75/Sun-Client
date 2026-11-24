package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;

import java.util.Collections;
import java.util.List;

/** In-game day number. */
public class DayHud extends TextHud {
    public DayHud() { super("Day Counter", "Days passed in this world", false, 0.995f, 0.86f); }

    @Override
    protected List<String> lines(boolean editing) {
        long t = mc.theWorld != null ? mc.theWorld.getWorldTime() : 0;
        return Collections.singletonList("Day " + (t / 24000L + 1));
    }
}
