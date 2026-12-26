package com.sunclient.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

/**
 * Text in Sun Client's typefaces (Inter for UI, Sora for display), loaded by Minecraft's own TrueType font provider
 * from assets/sunclient/font/*.json, so it goes through the normal (batched) text pipeline.
 */
public final class Text {
    private Text() {}

    public static final FontDescription UI = font("ui"), UI_BOLD = font("ui_bold"), DISPLAY = font("display"),
            DISPLAY_LIGHT = font("display_light"), SMALL = font("small");

    private static FontDescription font(String n) {
        return new FontDescription.Resource(ResourceLocation.fromNamespaceAndPath("sunclient", n));
    }

    public static Font font() { return Minecraft.getInstance().font; }

    public static MutableComponent of(String s, FontDescription f) {
        return Component.literal(s).withStyle(st -> st.withFont(f));
    }

    public static MutableComponent ui(String s) { return of(s, UI); }
    public static MutableComponent bold(String s) { return of(s, UI_BOLD); }

    public static int width(Component c) { return font().width(c); }
    public static int width(String s, FontDescription f) { return font().width(of(s, f)); }

    public static void draw(GuiGraphics g, String s, FontDescription f, int x, int y, int color) {
        g.drawString(font(), of(s, f), x, y, color, false);
    }

    public static void draw(GuiGraphics g, Component c, int x, int y, int color) {
        g.drawString(font(), c, x, y, color, false);
    }

    public static void centered(GuiGraphics g, String s, FontDescription f, int cx, int y, int color) {
        Component c = of(s, f);
        g.drawString(font(), c, cx - font().width(c) / 2, y, color, false);
    }

    public static void right(GuiGraphics g, String s, FontDescription f, int rx, int y, int color) {
        Component c = of(s, f);
        g.drawString(font(), c, rx - font().width(c), y, color, false);
    }

    /** Draws text scaled around (x, y). */
    public static void scaled(GuiGraphics g, Component c, float x, float y, float scale, int color) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        g.drawString(font(), c, 0, 0, color, false);
        g.pose().popMatrix();
    }

    /** Shortens to fit maxWidth with an ellipsis. */
    public static String fit(String s, FontDescription f, int maxWidth) {
        if (width(s, f) <= maxWidth) return s;
        String e = "…";
        int lo = 0, hi = s.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (width(s.substring(0, mid) + e, f) <= maxWidth) lo = mid; else hi = mid - 1;
        }
        return s.substring(0, lo) + e;
    }
}
