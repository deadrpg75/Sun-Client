package com.sunclient.hooks;

import com.sunclient.ui.Theme;
import com.sunclient.ui.VortexScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

/**
 * Minecraft's own menus in the Sun Client look (as on 1.8.9): themed backgrounds, buttons and sliders, and on
 * Sunrise (light) their white text recoloured to ink. Containers, chat and Sun Client screens are left alone.
 */
public final class MenuTheme {
    private MenuTheme() {}

    /** True while a themed vanilla screen is being drawn. */
    public static boolean active;

    public static boolean themed(Screen s) {
        if (s == null || s instanceof VortexScreen || s instanceof AbstractContainerScreen || s instanceof ChatScreen) return false;
        return com.sunclient.config.ClientSettings.get().titleScreen;
    }

    public static boolean drawingThemed() {
        return active && themed(Minecraft.getInstance().screen);
    }

    /** Light themes only: near-white / grey text becomes the theme's ink; coloured text stays. */
    public static int remap(int color) {
        if (!active || !Theme.LIGHT) return color;
        return Theme.remapText(color);
    }
}
