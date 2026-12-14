package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ModeSetting;
import com.sunclient.module.setting.NumberSetting;

import java.util.Collections;
import java.util.List;

/** Java memory in use. */
public class MemoryHud extends TextHud {
    private final com.sunclient.module.setting.TemplateSetting tpl = template("Mem: [memory]");
    private final ModeSetting show = add(new ModeSetting("Show", "Percent and MB", "Percent", "MB"));
    private final BoolSetting label = add(new BoolSetting("Show label", true));
    private final NumberSetting warnAt = add(new NumberSetting("Turn red above", 85, 50, 100, 5, "%"));

    public MemoryHud() { super("Memory", "Memory used by the game", false, 0.005f, 0.585f); }

    @Override
    protected List<String> lines(boolean editing) {
        Runtime r = Runtime.getRuntime();
        long used = (r.totalMemory() - r.freeMemory()) >> 20, max = r.maxMemory() >> 20;
        long pct = used * 100 / Math.max(1, max);
        String pre = (label.on() ? "Mem " : "") + (warnAt.getInt() < 100 && pct >= warnAt.getInt() ? "\u00a7c" : "");
        if (show.is("Percent")) return Collections.singletonList(shaped(pre + pct + "%", "memory", pct + "%"));
        if (show.is("MB")) return Collections.singletonList(shaped(pre + used + "/" + max + " MB", "memory", used + "/" + max + " MB"));
        return Collections.singletonList(shaped(pre + pct + "%  " + used + "/" + max + " MB", "memory", pct + "%  " + used + "/" + max + " MB"));
    }
}
