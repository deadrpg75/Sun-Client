package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.util.CpsCounter;

import java.util.Collections;
import java.util.List;

public class CpsHud extends TextHud {
    private final BoolSetting showRight = add(new BoolSetting("Show right click", true));
    private final BoolSetting showLabel = add(new BoolSetting("Show label", true));

    public CpsHud() { super("CPS", "Clicks per second", true, 0.005f, 0.065f); }

    @Override
    protected List<String> lines(boolean editing) {
        String unit = showLabel.on() ? " CPS" : "";
        String text = showRight.on()
                ? CpsCounter.left() + " | " + CpsCounter.right() + unit
                : CpsCounter.left() + unit;
        return Collections.singletonList(text);
    }
}
