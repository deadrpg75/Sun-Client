package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;

import java.util.Collections;
import java.util.List;

/** In-game day number, optionally with the in-game clock time. */
public class DayHud extends TextHud {
    private final BoolSetting showTime = add(new BoolSetting("Show time", false));

    public DayHud() { super("Day Counter", "Days passed in this world", false, 0.995f, 0.86f); }

    @Override
    protected List<String> lines(boolean editing) {
        long t = mc.theWorld != null ? mc.theWorld.getWorldTime() : 0;
        String day = "Day " + (t / 24000L + 1);
        if (!showTime.on()) return Collections.singletonList(day);
        long tt = (t + 6000) % 24000;                       // tick 0 is 06:00
        return Collections.singletonList(String.format("%s  %02d:%02d", day, tt / 1000, (tt % 1000) * 60 / 1000));
    }
}
