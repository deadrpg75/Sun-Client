package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public class ClockHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("[time]");
    private final BoolSetting twentyFour = add(new BoolSetting("24-hour", false));
    private final BoolSetting seconds = add(new BoolSetting("Show seconds", false));

    public ClockHud() { super("Clock", "Real-world time", false, 0.005f, 0.175f); }

    @Override
    protected List<String> lines(boolean editing) {
        String pattern = (twentyFour.on() ? "HH:mm" : "h:mm") + (seconds.on() ? ":ss" : "") + (twentyFour.on() ? "" : " a");
        String t = new SimpleDateFormat(pattern).format(new Date());
        return Collections.singletonList(shaped(t, "time", t));
    }
}
