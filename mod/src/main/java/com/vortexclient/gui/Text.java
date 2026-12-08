package com.vortexclient.gui;

import com.vortexclient.config.ClientSettings;
import com.vortexclient.gui.font.TTF;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.GlStateManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Text for Vortex screens: sharp Inter by default, or Minecraft's pixel font when "Sharp text" is off.
 * {@code y} is the top of the line box; sizes are in GUI units (vanilla text is about 8).
 */
public final class Text {
    public static final String REGULAR = "Regular", MEDIUM = "Medium", SEMIBOLD = "SemiBold", BOLD = "Bold";
    /** Sora, the Horizon display face: titles, the wordmark, menu tabs. */
    public static final String DISPLAY_LIGHT = "Sora-Light", DISPLAY = "Sora-SemiBold";

    private Text() {}

    /** The face actually used: headings fall back to Inter when Look → Headings is Inter. */
    private static String face(String w) {
        if (!Look.interHeadings()) return w;
        return DISPLAY.equals(w) ? BOLD : DISPLAY_LIGHT.equals(w) ? REGULAR : w;
    }

    private static boolean sharp() { return ClientSettings.get().sharpText; }

    private static FontRenderer mcFont() { return Minecraft.getMinecraft().fontRendererObj; }

    private static float mcScale(float size) { return size / 9f; }

    private static String mcText(String s, String weight) {
        return (BOLD.equals(weight) || SEMIBOLD.equals(weight)) ? "§l" + s : s;
    }

    public static float draw(String s, float x, float y, float size, String weight, int color) {
        if (s == null || s.isEmpty()) return 0;
        weight = face(weight);
        if (sharp()) return TTF.get(weight, size).draw(s, x, y, color);
        float sc = mcScale(size);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y + size * 0.12f, 0);
        GlStateManager.scale(sc, sc, 1f);
        mcFont().drawString(mcText(s, weight), 0, 0, color, false);
        GlStateManager.popMatrix();
        return width(s, size, weight);
    }

    public static void centered(String s, float cx, float y, float size, String weight, int color) {
        draw(s, cx - width(s, size, weight) / 2f, y, size, weight, color);
    }

    public static void right(String s, float right, float y, float size, String weight, int color) {
        draw(s, right - width(s, size, weight), y, size, weight, color);
    }

    public static float width(String s, float size, String weight) {
        if (s == null) return 0;
        weight = face(weight);
        if (sharp()) return TTF.get(weight, size).width(s);
        return mcFont().getStringWidth(mcText(s, weight)) * mcScale(size);
    }

    public static float height(float size) {
        return sharp() ? TTF.get(REGULAR, size).height() : 9 * mcScale(size);
    }

    public static String trim(String s, float max, float size, String weight) {
        if (s == null) return "";
        if (width(s, size, weight) <= max) return s;
        while (s.length() > 1 && width(s + "…", size, weight) > max) s = s.substring(0, s.length() - 1);
        return s.trim() + "…";
    }

    public static List<String> wrap(String s, float max, float size, String weight) {
        List<String> out = new ArrayList<String>();
        if (s == null) return out;
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (width(next, size, weight) > max && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else {
                line = new StringBuilder(next);
            }
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
