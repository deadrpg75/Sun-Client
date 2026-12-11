package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.NumberSetting;

/** The boss health bar at the top of the screen: size, height, name, bar and colours. Drawn by MixinBossBar. */
public class BossBar extends Module {
    public static BossBar INSTANCE;

    public final BoolSetting showName = add(new BoolSetting("Show name", true));
    public final BoolSetting showBar = add(new BoolSetting("Show bar", true));
    public final BoolSetting showPercent = add(new BoolSetting("Show health %", false));
    public final NumberSetting scale = add(new NumberSetting("Size", 100, 50, 200, 5, "%"));
    public final NumberSetting yOffset = add(new NumberSetting("Move down", 0, 0, 120, 2, " px"));
    public final ColorSetting nameColor = add(new ColorSetting("Name color", 0xFFFFFFFF));
    public final ColorSetting barColor = add(new ColorSetting("Bar tint", 0xFFFFFFFF));
    public final BoolSetting shadow = add(new BoolSetting("Text shadow", true));

    public BossBar() {
        super("Boss Bar", "The health bar for bosses at the top of the screen", Category.HUD, true);
        withId("boss_bar");
        INSTANCE = this;
    }
}
