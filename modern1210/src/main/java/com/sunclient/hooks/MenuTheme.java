package com.sunclient.hooks;

import com.sunclient.ui.Theme;
import com.sunclient.ui.SunScreen;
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

    /** Above 0 while a tooltip draws (dark panels): text keeps its light colour there. */
    public static int keep;

    /** Above 0 while a list draws its rows: buttons there leave a gap, as the rows touch each other. */
    public static int list;

    public static boolean themed(Screen s) {
        if (s == null || s instanceof SunScreen || s instanceof AbstractContainerScreen || s instanceof ChatScreen) return false;
        // only Minecraft's own menus: mod screens (Sodium's video settings, Mod Menu, config screens) draw their
        // own panels and keep their own look
        if (!s.getClass().getName().startsWith("net.minecraft.")) return false;
        return com.sunclient.config.ClientSettings.get().titleScreen;
    }

    public static boolean drawingThemed() {
        return active && themed(Minecraft.getInstance().screen);
    }

    private static final net.minecraft.resources.ResourceLocation BUTTON = net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/gui/sprites/widget/button.png");
    private static long checked;
    private static boolean own;

    /** With the Esc menu set to "Minecraft": a resource pack that brings its own buttons gets to show them. */
    public static boolean packButtons() {
        if (com.sunclient.config.ClientSettings.get().radialPause) return false;
        long now = System.currentTimeMillis();
        if (now - checked > 1000) {
            checked = now;
            own = Minecraft.getInstance().getResourceManager().getResource(BUTTON).map(r -> !"vanilla".equals(r.sourcePackId())).orElse(false);
        }
        return own;
    }

    /** Light themes only: near-white / grey text becomes the theme's ink; coloured text stays. */
    public static boolean inkText() { return active && keep <= 0 && Theme.LIGHT; }

    public static int remap(int color) {
        if (!active || keep > 0 || !Theme.LIGHT) return color;
        return Theme.remapText(color);
    }
}
