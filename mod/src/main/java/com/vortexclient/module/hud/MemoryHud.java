package com.vortexclient.module.hud;

import com.vortexclient.module.TextHud;

import java.util.Collections;
import java.util.List;

/** Java memory in use. */
public class MemoryHud extends TextHud {
    public MemoryHud() { super("Memory", "Memory used by the game", false, 0.005f, 0.585f); }

    @Override
    protected List<String> lines(boolean editing) {
        Runtime r = Runtime.getRuntime();
        long used = (r.totalMemory() - r.freeMemory()) >> 20, max = r.maxMemory() >> 20;
        return Collections.singletonList("Mem " + (used * 100 / Math.max(1, max)) + "%  " + used + "/" + max + " MB");
    }
}
