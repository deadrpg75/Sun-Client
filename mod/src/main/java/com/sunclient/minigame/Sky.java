package com.sunclient.minigame;

import com.sunclient.gui.RenderUtil;
import com.sunclient.gui.Theme;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;

/** Minecraft-style sky for the minigames: the theme's sky gradient, a square sun and drifting blocky clouds. */
final class Sky {
    private Sky() {}

    static void draw(int w, int h, float scroll) {
        boolean day = Theme.LIGHT;
        RenderUtil.gradient(0, 0, w, h, day ? 0xFF7FA8FF : 0xFF1B2450, day ? 0xFFC6DCFF : 0xFFE0866A);
        // square sun (or moon) like the game's
        float s = h * 0.09f, sx = w * 0.78f, sy = h * 0.16f;
        RenderUtil.rect(sx - s * 0.8f, sy - s * 0.8f, s * 1.6f, s * 1.6f, day ? 0x30FFF3B0 : 0x30FFD0A0);
        RenderUtil.rect(sx - s / 2, sy - s / 2, s, s, day ? 0xFFFFF6C8 : 0xFFF2E6D0);
        // clouds: flat white rectangles in a grid, moving slowly
        int cell = Math.max(6, h / 40);
        for (int i = 0; i < 9; i++) {
            float cx = ((i * 97 + scroll * 40 * (1 + i % 3)) % (w + 200)) - 100;
            cx = w + 100 - (cx % (w + 200));
            float cy = h * (0.08f + (i % 4) * 0.07f);
            int len = 4 + (i * 7) % 6;
            for (int k = 0; k < len; k++) {
                float bx = cx + k * cell, by = cy + ((k * 3 + i) % 3 == 0 ? -cell : 0);
                RenderUtil.rect(bx, by, cell, cell, day ? 0xE6FFFFFF : 0x80C8C0E0);
            }
        }
    }
}

/** A Minecraft-style message panel (dark translucent box, shadowed font). */
final class Panel {
    private Panel() {}

    static void center(GuiScreen s, String title, String line) {
        FontRenderer fr = net.minecraft.client.Minecraft.getMinecraft().fontRendererObj;
        java.util.List<String> lines = fr.listFormattedStringToWidth(line, Math.max(120, s.width - 50));
        int w = fr.getStringWidth(title) * 2;
        for (String l : lines) w = Math.max(w, fr.getStringWidth(l));
        w += 30;
        int h = 40 + lines.size() * 10;
        int x = s.width / 2 - w / 2, y = s.height / 2 - h / 2;
        Gui.drawRect(x, y, x + w, y + h, 0xA0000000);
        Gui.drawRect(x, y, x + w, y + 1, 0x60FFFFFF);
        net.minecraft.client.renderer.GlStateManager.pushMatrix();
        net.minecraft.client.renderer.GlStateManager.scale(2, 2, 1);
        fr.drawStringWithShadow(title, (s.width / 2f) / 2f - fr.getStringWidth(title) / 2f, (y + 8) / 2f, 0xFFFFFF);
        net.minecraft.client.renderer.GlStateManager.popMatrix();
        for (int i = 0; i < lines.size(); i++)
            fr.drawStringWithShadow(lines.get(i), s.width / 2f - fr.getStringWidth(lines.get(i)) / 2f, y + 32 + i * 10, 0xDDDDDD);
    }
}
