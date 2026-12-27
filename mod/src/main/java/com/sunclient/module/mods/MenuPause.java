package com.sunclient.module.mods;

import com.sunclient.module.Category;
import com.sunclient.module.Module;
import net.minecraft.client.Minecraft;

/**
 * Menu Pause: the Right Shift menu (and every tab of it) pauses a singleplayer world, like the Esc menu does.
 * Minecraft itself never pauses on a server or an open LAN world, so this only ever stops your own world.
 */
public class MenuPause extends Module {
    public static MenuPause INSTANCE;

    public MenuPause() {
        super("Menu Pause", "Right Shift pauses singleplayer", Category.MODS, true);
        withId("menu_pause");
        INSTANCE = this;
    }

    /** True if the Solar menu should pause the game right now. */
    public static boolean pauses() {
        Minecraft mc = Minecraft.getMinecraft();
        return INSTANCE != null && INSTANCE.isEnabled() && mc.theWorld != null && mc.isSingleplayer();
    }
}
