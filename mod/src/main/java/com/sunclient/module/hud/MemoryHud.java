package com.sunclient.module.hud;

import com.sunclient.module.TextHud;
import com.sunclient.module.setting.ModeSetting;

import java.util.Collections;
import java.util.List;

/** Java memory in use. */
public class MemoryHud extends TextHud {
    private final ModeSetting show = add(new ModeSetting("Show", "Percent and MB", "Percent", "MB"));

    public MemoryHud() { super("Memory", "Memory used by the game", false, 0.005f, 0.585f); }

    @Override
    protected List<String> lines(boolean editing) {
        Runtime r = Runtime.getRuntime();
        long used = (r.totalMemory() - r.freeMemory()) >> 20, max = r.maxMemory() >> 20;
        long pct = used * 100 / Math.max(1, max);
        if (show.is("Percent")) return Collections.singletonList("Mem " + pct + "%");
        if (show.is("MB")) return Collections.singletonList("Mem " + used + "/" + max + " MB");
        return Collections.singletonList("Mem " + pct + "%  " + used + "/" + max + " MB");
    }
}
