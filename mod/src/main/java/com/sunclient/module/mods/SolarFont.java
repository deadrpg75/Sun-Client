package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import com.sunclient.module.setting.BoolSetting;
import com.sunclient.module.setting.ColorSetting;
import com.sunclient.module.setting.NumberSetting;

/**
 * The sharp Sun font (Inter) for Minecraft's menus and the HUD. Off by default, so text uses Minecraft's
 * font from your resource pack. (Sun's own screens are set separately: Sun Settings → Sharp text.)
 */
public class SolarFont extends Module {
    public static SolarFont INSTANCE;
    public final BoolSetting menus = add(new BoolSetting("Minecraft menus", true));
    public final BoolSetting hud = add(new BoolSetting("HUD", true));
    public final NumberSetting opacity = add(new NumberSetting("Opacity", 100, 20, 100, 5, "%"));
    public final ColorSetting color = add(new ColorSetting("HUD text color", 0xFFFFFFFF));

    public SolarFont() {
        super("Solar Font", "Sharp font for menus and the HUD instead of your resource pack's font", Category.MODS, false);
        withId("vortex_font");
        INSTANCE = this;
    }

    public static boolean forMenus() { return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.menus.on(); }

    public static boolean forHud() { return INSTANCE != null && INSTANCE.isEnabled() && INSTANCE.hud.on(); }
}
