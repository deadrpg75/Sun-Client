package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;

import java.util.Collections;
import java.util.List;

/** In-game day number, optionally with the in-game clock time. */
public class DayHud extends TextHud {
    private final BoolSetting showTime = add(new BoolSetting("Show time", false));
    private final BoolSetting twelveHour = add(new BoolSetting("12-hour clock", false));
    private final BoolSetting moon = add(new BoolSetting("Show moon phase", false));
    private static final String[] MOONS = {"Full moon", "Waning gibbous", "Last quarter", "Waning crescent", "New moon", "Waxing crescent", "First quarter", "Waxing gibbous"};

    public DayHud() { super("Day Counter", "Days passed in this world", false, 0.995f, 0.86f); }

    @Override
    protected List<String> lines(boolean editing) {
        long t = mc.theWorld != null ? mc.theWorld.getWorldTime() : 0;
        String day = "Day " + (t / 24000L + 1);
        if (moon.on()) day += "  " + MOONS[(int) (t / 24000L % 8)];
        if (!showTime.on()) return Collections.singletonList(day);
        long tt = (t + 6000) % 24000;                       // tick 0 is 06:00
        long h = tt / 1000, m = (tt % 1000) * 60 / 1000;
        if (twelveHour.on()) return Collections.singletonList(String.format("%s  %d:%02d %s", day, h % 12 == 0 ? 12 : h % 12, m, h < 12 ? "AM" : "PM"));
        return Collections.singletonList(String.format("%s  %02d:%02d", day, h, m));
    }
}
