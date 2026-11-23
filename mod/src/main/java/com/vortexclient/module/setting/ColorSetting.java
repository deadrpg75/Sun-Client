package com.vortexclient.module.setting;

import com.google.gson.JsonObject;

/** Colour picked from a palette: left-click for next, right-click for previous. */
public class ColorSetting extends Setting<Integer> {
    public static final int[] PALETTE = {
            0xFFFFFFFF, 0xFF8A7CFF, 0xFF5AC8FA, 0xFF34C759, 0xFFFFD60A,
            0xFFFF9F0A, 0xFFFF453A, 0xFFFF6FB5, 0xFFAAAAAA, 0xFF000000,
    };

    public ColorSetting(String name, int def) { super(name, def); }

    public int argb() { return value; }

    public void cycle(int dir) {
        int idx = 0;
        for (int i = 0; i < PALETTE.length; i++) if ((PALETTE[i] & 0xFFFFFF) == (value & 0xFFFFFF)) idx = i;
        int next = (idx + dir + PALETTE.length) % PALETTE.length;
        int alpha = value & 0xFF000000;
        set((PALETTE[next] & 0xFFFFFF) | (alpha == 0 ? 0xFF000000 : alpha));
    }

    @Override
    public void save(JsonObject o) { o.addProperty(getId(), String.format("#%08X", value)); }

    @Override
    public void load(JsonObject o) {
        if (!o.has(getId())) return;
        try {
            set((int) Long.parseLong(o.get(getId()).getAsString().replace("#", ""), 16));
        } catch (Exception ignored) {}
    }
}
