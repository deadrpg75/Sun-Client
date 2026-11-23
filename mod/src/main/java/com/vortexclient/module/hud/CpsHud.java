package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.util.CpsCounter;

import java.util.Collections;
import java.util.List;

public class CpsHud extends TextHud {
    private final BoolSetting showRight = add(new BoolSetting("Show right click", true));

    public CpsHud() { super("CPS", "Clicks per second", true, 0.005f, 0.065f); }

    @Override
    protected List<String> lines(boolean editing) {
        String text = showRight.on()
                ? CpsCounter.left() + " | " + CpsCounter.right() + " CPS"
                : CpsCounter.left() + " CPS";
        return Collections.singletonList(text);
    }
}
