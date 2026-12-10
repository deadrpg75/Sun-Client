package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.NumberSetting;

/** Dropped items as flat pictures that always face you. Gravity (item physics) wins when both are on. */
public class Items2D extends Module {
    public static Items2D INSTANCE;
    public final NumberSetting size = add(new NumberSetting("Size", 100, 50, 200, 5, "%"));
    public final BoolSetting bob = add(new BoolSetting("Bob up and down", true));
    public final BoolSetting blocks = add(new BoolSetting("Blocks flat too", true));

    public Items2D() {
        super("2D Items", "Dropped items are flat pictures that always face you", Category.MODS, false);
        withId("items_2d");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled() && !ItemPhysics.on(); }
}
