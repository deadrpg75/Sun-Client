package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.NumberSetting;

/** Enchantment glint colour, rainbow and speed, on items and armour. Hooks: MixinGlint. */
public class GlintColorizer extends Module {
    public static GlintColorizer INSTANCE;
    public final ColorSetting color = add(new ColorSetting("Glint colour", 0xFF8040CC));
    public final BoolSetting rainbow = add(new BoolSetting("Rainbow", false));
    public final NumberSetting rainbowSpeed = add(new NumberSetting("Rainbow speed", 100, 10, 400, 10, "%"));
    public final NumberSetting speed = add(new NumberSetting("Glint speed", 100, 10, 400, 10, "%"));
    public final BoolSetting armour = add(new BoolSetting("Armour too", true));

    public GlintColorizer() {
        super("Glint Colorizer", "Change the colour and speed of the enchantment glint", Category.MODS, false);
        withId("glint_colorizer");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }

    public int argb() {
        if (!rainbow.get()) return color.get();
        float h = (System.currentTimeMillis() % (long) (4000 / (rainbowSpeed.getFloat() / 100f))) / (4000 / (rainbowSpeed.getFloat() / 100f));
        return 0xFF000000 | (java.awt.Color.HSBtoRGB(h, 0.75f, 1f) & 0xFFFFFF);
    }

    /** The glint's scroll period in ms (vanilla 3000 / 4873). */
    public static float period(float vanilla) {
        if (!on()) return vanilla;
        return Math.max(50, vanilla / (INSTANCE.speed.getFloat() / 100f));
    }
}
