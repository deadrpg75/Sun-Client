package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.util.CpsCounter;

import java.util.Collections;
import java.util.List;

public class CpsHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("CPS: [cps]");
    private final BoolSetting showRight = add(new BoolSetting("Show right click", true));
    private final BoolSetting showLabel = add(new BoolSetting("Show label", true));
    private final com.sunclient.module.setting.TextSetting separator = add(new com.sunclient.module.setting.TextSetting("Separator", " | "));
    private final BoolSetting labelFirst = add(new BoolSetting("Label before the number", false));

    public CpsHud() { super("CPS", "Clicks per second", true, 0.005f, 0.065f); }

    @Override
    protected List<String> lines(boolean editing) {
        String nums = showRight.on() ? CpsCounter.left() + separator.get() + CpsCounter.right() : String.valueOf(CpsCounter.left());
        if (!showLabel.on()) return Collections.singletonList(nums);
        return Collections.singletonList(shaped(labelFirst.on() ? "CPS: " + nums : nums + " CPS", "cps", nums));
    }
}
