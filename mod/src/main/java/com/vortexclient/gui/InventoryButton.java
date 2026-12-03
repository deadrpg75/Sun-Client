package com.vortexclient.gui;

import com.vortexclient.config.ClientSettings;
import com.vortexclient.util.Cosmetics;
import com.vortexclient.util.UiSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

/** The sun button by your inventory (Right Shift → Cosmetics → Inventory: above, below, left, right or off): opens the Solar menu. */
public final class InventoryButton {
    private InventoryButton() {}

    private static final float S = 18;
    private static float hover;
    private static long last;

    public static boolean applies(GuiScreen s) {
        return (s instanceof GuiInventory || s instanceof GuiContainerCreative) && !"Off".equals(ClientSettings.get().invIcon);
    }

    private static int field(GuiContainer g, String... names) {
        try { return ReflectionHelper.<Integer, GuiContainer>getPrivateValue(GuiContainer.class, g, names); }
        catch (Exception e) { return 0; }
    }

    private static float[] spot(GuiScreen s) {
        if (!applies(s)) return null;
        GuiContainer g = (GuiContainer) s;
        float l = field(g, "guiLeft", "field_147003_i"), t = field(g, "guiTop", "field_147009_r");
        float w = field(g, "xSize", "field_146999_f"), h = field(g, "ySize", "field_147000_g");
        if (w == 0) { w = 176; h = 166; l = (s.width - w) / 2f; t = (s.height - h) / 2f; }
        if (s instanceof GuiContainerCreative) { t -= 28; h += 56; }     // past the tabs above and below
        String spot = ClientSettings.get().invIcon;
        if (spot.equals("Below")) return new float[]{l + (w - S) / 2f, t + h + 4};
        if (spot.equals("Left")) return new float[]{l - S - 4, t + 4};
        if (spot.equals("Right")) return new float[]{l + w + 4, t + 4};
        return new float[]{l + (w - S) / 2f, t - S - 4};
    }

    public static void draw(GuiScreen s, int mx, int my) {
        float[] p = spot(s);
        if (p == null) return;
        long now = System.nanoTime();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1e9f);
        last = now;
        boolean over = mx >= p[0] && my >= p[1] && mx < p[0] + S && my < p[1] + S;
        hover += ((over ? 1 : 0) - hover) * (1 - (float) Math.exp(-dt * 14));
        float grow = hover * 1.5f;
        int ic = Cosmetics.iconColor(ClientSettings.get().iconColor);
        RenderUtil.roundedRect(p[0] - grow, p[1] - grow, S + grow * 2, S + grow * 2, 5 + grow, Theme.alpha(0x14161C, 0xB4 + (int) (0x30 * hover)));
        RenderUtil.roundedRect(p[0] + 4, p[1] - grow, S - 8, 0.8f, 0.4f, Theme.alpha(ic, 0x90 + (int) (0x6F * hover)));
        float is = 12 + hover * 1.5f;
        RenderUtil.icon("solar", p[0] + (S - is) / 2f, p[1] + (S - is) / 2f, is, ic);
        if (hover > 0.05f) {
            String t = "Sun Client";
            float tw = Text.width(t, 7, Text.SEMIBOLD) + 10;
            float tx = p[0] + S / 2f - tw / 2f, ty = p[1] - 14;
            RenderUtil.roundedRect(tx, ty, tw, 11, 3, Theme.alpha(0x14161C, (int) (0xD8 * hover)));
            Text.centered(t, tx + tw / 2f, ty + (11 - Text.height(7)) / 2f, 7, Text.SEMIBOLD, Theme.alpha(0xFFFFFF, Math.max(4, (int) (0xFF * hover))));
        }
        net.minecraft.client.renderer.GlStateManager.color(1f, 1f, 1f, 1f);
    }

    /** True when the click opened the menu. */
    public static boolean click(GuiScreen s, int mx, int my) {
        float[] p = spot(s);
        if (p == null || mx < p[0] || my < p[1] || mx >= p[0] + S || my >= p[1] + S) return false;
        UiSound.click();
        Minecraft.getMinecraft().displayGuiScreen(new ModMenuScreen(s));
        return true;
    }
}
