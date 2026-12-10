package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.ModeSetting;

/** Potions shimmer with the enchantment glint, coloured like the potion or a colour you pick. Hooks: MixinGlint. */
public class ShinyPots extends Module {
    public static ShinyPots INSTANCE;
    public final ModeSetting colour = add(new ModeSetting("Shine colour", "Potion colour", "Custom", "Normal glint"));
    public final ColorSetting custom = add(new ColorSetting("Custom colour", 0xFFFF6FB0));
    public final BoolSetting water = add(new BoolSetting("Water bottles too", false));

    public ShinyPots() {
        super("Shiny Pots", "Potions shimmer like enchanted items, in the potion's own colour", Category.MODS, false);
        withId("shiny_pots");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }
}
