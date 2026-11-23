package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import com.vortexclient.module.setting.BoolSetting;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public class ClockHud extends TextHud {
    private final BoolSetting twentyFour = add(new BoolSetting("24-hour", false));

    public ClockHud() { super("Clock", "Real-world time", false, 0.005f, 0.175f); }

    @Override
    protected List<String> lines(boolean editing) {
        String pattern = twentyFour.on() ? "HH:mm" : "h:mm a";
        return Collections.singletonList(new SimpleDateFormat(pattern).format(new Date()));
    }
}
