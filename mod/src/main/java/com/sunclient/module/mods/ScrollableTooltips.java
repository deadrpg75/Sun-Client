package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;

/** Scroll long item tooltips with the mouse wheel (Shift = sideways) and resize them. Hook: MixinTooltips. */
public class ScrollableTooltips extends Module {
    public static ScrollableTooltips INSTANCE;
    public final NumberSetting scale = add(new NumberSetting("Size", 100, 50, 150, 5, "%"));
    public final NumberSetting speed = add(new NumberSetting("Scroll speed", 10, 2, 40, 1, " px"));
    public final BoolSetting reset = add(new BoolSetting("Reset on a new item", true));

    public int scrollX, scrollY;
    public long lastTooltip;
    public int lastHash;

    public ScrollableTooltips() {
        super("Scrollable Tooltips", "Scroll and resize long item tooltips", Category.MODS, false);
        withId("scrollable_tooltips");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }

    /** Mouse wheel while a tooltip showed in the last frames. True = the wheel was used here. */
    public boolean wheel(int d) {
        if (d == 0 || System.currentTimeMillis() - lastTooltip > 150) return false;
        int step = (d > 0 ? 1 : -1) * speed.getInt();
        if (org.lwjgl.input.Keyboard.isKeyDown(org.lwjgl.input.Keyboard.KEY_LSHIFT) || org.lwjgl.input.Keyboard.isKeyDown(org.lwjgl.input.Keyboard.KEY_RSHIFT)) scrollX += step;
        else scrollY += step;
        return true;
    }
}
