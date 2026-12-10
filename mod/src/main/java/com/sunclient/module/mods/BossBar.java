package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;

/** Boss bar (Ender Dragon, Wither): on by default. Turn it off to hide the bar at the top of the screen. */
public class BossBar extends Module {
    public static BossBar INSTANCE;

    public BossBar() {
        super("Boss Bar", "The health bar for bosses at the top of the screen", Category.HUD, true);
        withId("boss_bar");
        INSTANCE = this;
    }
}
