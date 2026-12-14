package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;

import java.util.Collections;
import java.util.List;

/** Time since the game was started this session (not the server or world). */
public class SessionPlaytimeHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Session [time]");
    private static long STARTED = System.currentTimeMillis();
    private final ModeSetting style = add(new ModeSetting("Style", "1h 04m", "1:04:09", "Minutes"));
    private final BoolSetting label = add(new BoolSetting("Show label", true));
    private final com.sunclient.module.setting.ActionSetting reset = add(new com.sunclient.module.setting.ActionSetting("Start counting again", "Reset", new Runnable() {
        public void run() { STARTED = System.currentTimeMillis(); }
    }));

    public SessionPlaytimeHud() { super("Session Playtime", "Playtime since game start", false, 0.005f, 0.165f); }

    @Override
    protected List<String> lines(boolean editing) {
        long secs = (System.currentTimeMillis() - STARTED) / 1000;
        long h = secs / 3600, m = (secs / 60) % 60, s = secs % 60;
        String time;
        if (style.is("Minutes")) time = (secs / 60) + " min";
        else if (style.is("1:04:09")) time = String.format("%d:%02d:%02d", h, m, s);
        else time = h > 0 ? h + "h " + String.format("%02dm", m) : m + "m " + String.format("%02ds", s);
        return Collections.singletonList(shaped(label.on() ? "Session " + time : time, "time", time));
    }
}
