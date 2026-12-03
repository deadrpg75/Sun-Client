package com.sunclient.ui;

import com.sunclient.config.ClientSettings;
import com.sunclient.mixin.ContainerScreenAccess;
import com.sunclient.util.Cosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;

/** The ☀ button by your inventory (Right Shift → Cosmetics → Inventory: above, below, left, right or off): opens the Solar menu. */
public final class InventoryButton {
    private InventoryButton() {}

    private static final float S = 18;
    private static float hover;
    private static long last;

    public static boolean applies(Screen s) {
        return (s instanceof InventoryScreen || s instanceof CreativeModeInventoryScreen) && !"Off".equals(ClientSettings.get().invIcon);
    }

    /** Top-left of the button, or null. */
    private static float[] spot(Screen s) {
        if (!applies(s)) return null;
        ContainerScreenAccess a = (ContainerScreenAccess) s;
        float l = a.sun$left(), t = a.sun$top(), w = a.sun$width(), h = a.sun$height();
        if (s instanceof CreativeModeInventoryScreen) { t -= 28; h += 56; }     // past the tabs above and below
        switch (ClientSettings.get().invIcon) {
            case "Below": return new float[]{l + (w - S) / 2f, t + h + 4};
            case "Left": return new float[]{l - S - 4, t + 4};
            case "Right": return new float[]{l + w + 4, t + 4};
            default: return new float[]{l + (w - S) / 2f, t - S - 4};
        }
    }

    public static void draw(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        float[] p = spot(s);
        if (p == null) return;
        RenderUtil.G = g;
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        boolean over = mx >= p[0] && my >= p[1] && mx < p[0] + S && my < p[1] + S;
        hover += ((over ? 1 : 0) - hover) * (1 - (float) Math.exp(-dt * 14));
        float grow = hover * 1.5f;
        RenderUtil.roundedRect(p[0] - grow, p[1] - grow, S + grow * 2, S + grow * 2, 5 + grow, Theme.alpha(0x14161C, 0xB4 + (int) (0x30 * hover)));
        RenderUtil.roundedRect(p[0] + 4, p[1] - grow, S - 8, 0.8f, 0.4f, Theme.alpha(Cosmetics.iconColor(ClientSettings.get().iconColor), 0x90 + (int) (0x6F * hover)));
        float is = 12 + hover * 1.5f;
        RenderUtil.icon("solar", p[0] + (S - is) / 2f, p[1] + (S - is) / 2f, is, Cosmetics.iconColor(ClientSettings.get().iconColor));
        if (hover > 0.05f) {
            String t = "Sun Client";
            float tw = Text.width(t, 7, Text.SEMIBOLD) + 10;
            float tx = p[0] + S / 2f - tw / 2f, ty = p[1] - 14;
            if (ClientSettings.get().invIcon.equals("Above")) ty = p[1] - 14;
            RenderUtil.roundedRect(tx, ty, tw, 11, 3, Theme.alpha(0x14161C, (int) (0xD8 * hover)));
            Text.centered(t, tx + tw / 2f, ty + (11 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.alpha(0xFFFFFF, (int) (0xFF * hover)));
        }
    }

    /** True when the click opened the menu. */
    public static boolean click(Screen s, double mx, double my) {
        float[] p = spot(s);
        if (p == null || mx < p[0] || my < p[1] || mx >= p[0] + S || my >= p[1] + S) return false;
        UiSound.click();
        Minecraft.getInstance().gui.setScreen(new ModMenuScreen(s));
        return true;
    }
}
