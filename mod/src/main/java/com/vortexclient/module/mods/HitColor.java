package com.vortexclient.module.mods;

import com.vortexclient.module.Category;
import com.vortexclient.module.Module;
import com.vortexclient.module.setting.BoolSetting;
import com.vortexclient.module.setting.ColorSetting;
import com.vortexclient.module.setting.NumberSetting;

/**
 * The tint players and mobs flash when they take damage (vanilla: red at 30%). Hooks: MixinHitColor replaces
 * the four values RendererLivingEntity.setBrightness puts into its colour buffer; MixinArmorHitColor makes the
 * armour layer take the tint too (1.8 stopped tinting armour; 1.7 did).
 */
public class HitColor extends Module {
    public static HitColor INSTANCE;

    public final ColorSetting color = add(new ColorSetting("Colour", 0xFFFF453A));
    public final NumberSetting opacity = add(new NumberSetting("Opacity", 30, 5, 100, 5, "%"));
    public final BoolSetting armor = add(new BoolSetting("Tint armour too", true));

    public HitColor() {
        super("Sunburn", "Hit colour: the tint enemies flash when you hit them, with your colour and opacity", Category.MODS, false);
        withId("hit_color");
        INSTANCE = this;
    }

    public static boolean on() { return INSTANCE != null && INSTANCE.isEnabled(); }

    /** Component i of the tint (0 red, 1 green, 2 blue, 3 alpha), or the vanilla value when off. */
    public static float component(int i, float vanilla) {
        if (!on()) return vanilla;
        int c = INSTANCE.color.argb();
        switch (i) {
            case 0: return ((c >> 16) & 0xFF) / 255f;
            case 1: return ((c >> 8) & 0xFF) / 255f;
            case 2: return (c & 0xFF) / 255f;
            default: return INSTANCE.opacity.getFloat() / 100f;
        }
    }
}
