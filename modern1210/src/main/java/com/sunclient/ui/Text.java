package com.sunclient.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 1.8.9 Sun Client text on 1.21.11: Inter and Sora by weight, sizes in GUI units, {@code y} = top of the line box.
 * Each weight exists at three base sizes (8, 13, 26) so glyphs are drawn close to 1:1 and stay sharp.
 */
public final class Text {
    public static final String REGULAR = "Regular", MEDIUM = "Medium", SEMIBOLD = "SemiBold", BOLD = "Bold";
    public static final String DISPLAY_LIGHT = "Sora-Light", DISPLAY = "Sora-SemiBold";

    private Text() {}

    private static final int[] BASES = {8, 13, 26};
    private static final Map<String, FontDescription> FONTS = new HashMap<>();

    private static int base(float size) {
        for (int b : BASES) if (size <= b * 1.05f) return b;
        return 26;
    }

    /** The face actually used: headings fall back to Inter when Look → Headings is Inter. */
    private static String face(String w) {
        if (!Look.interHeadings()) return w;
        return DISPLAY.equals(w) ? BOLD : DISPLAY_LIGHT.equals(w) ? REGULAR : w;
    }

    private static FontDescription font(String weight, int base) {
        weight = face(weight);
        String key = weight + base;
        FontDescription f = FONTS.get(key);
        if (f == null) {
            String n;
            switch (weight) {
                case MEDIUM: n = "t_medium_"; break;
                case SEMIBOLD: n = "t_semibold_"; break;
                case BOLD: n = "t_bold_"; break;
                case DISPLAY_LIGHT: n = "t_sora_light_"; break;
                case DISPLAY: n = "t_sora_semibold_"; break;
                default: n = "t_regular_";
            }
            f = new FontDescription.Resource(ResourceLocation.fromNamespaceAndPath("sunclient", n + base));
            FONTS.put(key, f);
        }
        return f;
    }

    private static Font mc() { return Minecraft.getInstance().font; }

    static MutableComponent comp(String s, String weight, int base) {
        FontDescription f = font(weight, base);
        return Component.literal(s).withStyle(st -> st.withFont(f));
    }

    private static boolean sora(String w) { w = face(w); return DISPLAY.equals(w) || DISPLAY_LIGHT.equals(w); }

    /** Draws and returns the width. */
    public static float draw(String s, float x, float y, float size, String weight, int color) {
        if (s == null || s.isEmpty() || RenderUtil.G == null) return 0;
        int b = base(size);
        float k = size / b;
        RenderUtil.G.pose().pushMatrix();
        // Minecraft puts every font's baseline 7 units down whatever its size; move it to about 1 em below the line's top
        RenderUtil.G.pose().translate(x, y + size * (sora(weight) ? 1.04f : 1f) - 7 * k);
        RenderUtil.G.pose().scale(k, k);
        RenderUtil.G.drawString(mc(), comp(s, weight, b), 0, 0, color, false);
        RenderUtil.G.pose().popMatrix();
        return width(s, size, weight);
    }

    public static void centered(String s, float cx, float y, float size, String weight, int color) {
        draw(s, cx - width(s, size, weight) / 2f, y, size, weight, color);
    }

    public static void right(String s, float right, float y, float size, String weight, int color) {
        draw(s, right - width(s, size, weight), y, size, weight, color);
    }

    public static float width(String s, float size, String weight) {
        if (s == null || s.isEmpty()) return 0;
        int b = base(size);
        return mc().width(comp(s, weight, b)) * (size / b);
    }

    /** Height of a line (ascent + descent). */
    public static float height(float size) { return size * 1.21f; }

    public static String trim(String s, float max, float size, String weight) {
        if (s == null) return "";
        if (width(s, size, weight) <= max) return s;
        while (s.length() > 1 && width(s + "…", size, weight) > max) s = s.substring(0, s.length() - 1);
        return s.trim() + "…";
    }

    public static List<String> wrap(String s, float max, float size, String weight) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            String next = line.length() == 0 ? word : line + " " + word;
            if (width(next, size, weight) > max && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else line = new StringBuilder(next);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
